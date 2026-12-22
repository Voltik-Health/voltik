// Package sms sends the escalation texts of critical alerts (SRS UC117) and
// checks the delivery receipts (UC121).
//
// Until the project has an SMS provider account, the Log sender only writes
// to the API log, so the escalation can be seen working without sending
// anything; each text is recorded as failed, because nobody received it.
// With SMS_PROVIDER=twilio the texts go through Twilio.
package sms

import (
	"context"
	"crypto/hmac"
	"crypto/sha1"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"net/url"
	"regexp"
	"sort"
	"strings"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

// Errors of a send.
var (
	// ErrRetryable is a temporary failure of the provider: try again later.
	ErrRetryable = errors.New("sms: temporary failure")
	// ErrNotConfigured: no SMS provider on this server (SMS_PROVIDER=log).
	ErrNotConfigured = errors.New("not sent: no SMS provider is configured on this server (SMS_PROVIDER=log)")
)

// Sender sends one text.
type Sender interface {
	Name() string // stored in sms_messages.provider
	Send(ctx context.Context, to, body string) (messageID string, err error)
}

// Log writes the text to the log instead of sending it, and fails with
// ErrNotConfigured. The phone number is masked and the body is left out,
// because it has health data.
type Log struct{ Logger *slog.Logger }

func (Log) Name() string { return "log" }

func (l Log) Send(_ context.Context, to, body string) (string, error) {
	l.Logger.Warn("sms not sent: no SMS provider configured (SMS_PROVIDER=log)",
		"to", mask(to), "characters", len([]rune(body)))
	return "", ErrNotConfigured
}

func mask(phone string) string {
	if len(phone) <= 4 {
		return "****"
	}
	return strings.Repeat("*", len(phone)-4) + phone[len(phone)-4:]
}

// phoneLike finds phone numbers inside provider messages ("The 'To' number
// +351912345678 is not a valid phone number").
var phoneLike = regexp.MustCompile(`\+?\d[\d ]{6,}\d`)

// maskPhones hides the phone numbers of a provider message before it is
// logged or stored.
func maskPhones(s string) string {
	return phoneLike.ReplaceAllStringFunc(s, func(p string) string { return mask(strings.ReplaceAll(p, " ", "")) })
}

// Twilio sends through the Twilio Messages API.
type Twilio struct {
	AccountSID     string
	AuthToken      string
	From           string // a Twilio number or an alphanumeric sender id
	StatusCallback string // public URL of POST /v1/webhooks/sms
	Client         *http.Client
	BaseURL        string // tests only
}

func (Twilio) Name() string { return "twilio" }

func (t Twilio) Send(ctx context.Context, to, body string) (string, error) {
	base := t.BaseURL
	if base == "" {
		base = "https://api.twilio.com"
	}
	form := url.Values{"To": {to}, "From": {t.From}, "Body": {body}}
	if t.StatusCallback != "" {
		form.Set("StatusCallback", t.StatusCallback)
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodPost,
		base+"/2010-04-01/Accounts/"+url.PathEscape(t.AccountSID)+"/Messages.json", strings.NewReader(form.Encode()))
	if err != nil {
		return "", err
	}
	req.SetBasicAuth(t.AccountSID, t.AuthToken)
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	client := t.Client
	if client == nil {
		client = &http.Client{Timeout: 10 * time.Second}
	}
	resp, err := client.Do(req)
	if err != nil {
		return "", fmt.Errorf("%w: %v", ErrRetryable, err)
	}
	defer resp.Body.Close()
	raw, _ := io.ReadAll(io.LimitReader(resp.Body, 32<<10))
	var out struct {
		SID     string `json:"sid"`
		Code    int    `json:"code"`
		Message string `json:"message"`
	}
	_ = json.Unmarshal(raw, &out)
	switch {
	case resp.StatusCode == http.StatusCreated || resp.StatusCode == http.StatusOK:
		return out.SID, nil
	case resp.StatusCode == http.StatusTooManyRequests || resp.StatusCode >= 500:
		return "", fmt.Errorf("%w: twilio %d", ErrRetryable, resp.StatusCode)
	}
	return "", fmt.Errorf("twilio %d (code %d): %s", resp.StatusCode, out.Code, maskPhones(out.Message))
}

// ValidTwilioSignature checks the X-Twilio-Signature of a webhook: the
// base64 HMAC-SHA1 of the full URL followed by every POST field (name and
// value) in alphabetical order, keyed with the auth token.
func ValidTwilioSignature(authToken, fullURL string, form url.Values, signature string) bool {
	keys := make([]string, 0, len(form))
	for k := range form {
		keys = append(keys, k)
	}
	sort.Strings(keys)
	var b strings.Builder
	b.WriteString(fullURL)
	for _, k := range keys {
		for _, v := range form[k] {
			b.WriteString(k)
			b.WriteString(v)
		}
	}
	mac := hmac.New(sha1.New, []byte(authToken))
	mac.Write([]byte(b.String()))
	expected := base64.StdEncoding.EncodeToString(mac.Sum(nil))
	return hmac.Equal([]byte(expected), []byte(signature))
}

// Store is what the SMS outbox needs from the database. Like the push
// results, the writes carry the attempt each text was claimed with.
type Store interface {
	ClaimSMSJobs(ctx context.Context, now time.Time, limit int) ([]domain.SMSJob, error)
	SMSSent(ctx context.Context, id uuid.UUID, attempt int, provider, providerID string) error
	SMSRetry(ctx context.Context, id uuid.UUID, attempt int, retryAt time.Time, reason string) error
	SMSFailed(ctx context.Context, id uuid.UUID, attempt int, reason string) error
	ReleaseSMSJobs(ctx context.Context, jobs []domain.SMSJob) error
}

// Outbox sends the pending escalation texts.
type Outbox struct {
	store  Store
	sender Sender
	log    *slog.Logger
	now    func() time.Time
}

const (
	claimBatch    = 5
	sendTimeout   = 10 * time.Second
	recordTimeout = 5 * time.Second
)

func NewOutbox(store Store, sender Sender, log *slog.Logger) *Outbox {
	return &Outbox{store: store, sender: sender, log: log, now: time.Now}
}

// Drain sends every escalation text that is due, and then a few of the
// notices to new contacts. A text that fails for a temporary reason is tried
// 3 times, one that fails for good only once, and then marked failed (UC117
// A1); the escalation goes on with the next contact. When ctx is cancelled
// (the API is stopping), the texts claimed and not tried are given back.
func (o *Outbox) Drain(ctx context.Context) {
	for ctx.Err() == nil {
		jobs, err := o.store.ClaimSMSJobs(ctx, o.now(), claimBatch)
		if err != nil {
			o.log.Warn("sms outbox: could not read pending texts", "error", err)
			return
		}
		notices := false
		for i, j := range jobs {
			if ctx.Err() != nil {
				o.record(ctx, func(c context.Context) error { return o.store.ReleaseSMSJobs(c, jobs[i:]) })
				return
			}
			o.send(ctx, j)
			notices = notices || j.Notice
		}
		// The escalations are claimed first, so a batch with a notice had the last
		// ones. The other notices wait for the next Drain: sent all at once, they
		// could hold up the next step of an escalation.
		if len(jobs) < claimBatch || notices {
			return
		}
	}
}

// record writes a result with its own deadline, even when ctx was cancelled
// meanwhile: otherwise the text would stay leased and be sent twice.
func (o *Outbox) record(ctx context.Context, write func(context.Context) error) {
	ctx, cancel := context.WithTimeout(context.WithoutCancel(ctx), recordTimeout)
	defer cancel()
	if err := write(ctx); err != nil {
		o.log.Warn("sms outbox: could not record the result", "error", err)
	}
}

func (o *Outbox) send(ctx context.Context, j domain.SMSJob) {
	if j.Cancelled != "" {
		o.record(ctx, func(c context.Context) error { return o.store.SMSFailed(c, j.ID, j.Attempts, j.Cancelled) })
		return
	}
	sendCtx, cancel := context.WithTimeout(context.WithoutCancel(ctx), sendTimeout)
	defer cancel()
	id, err := o.sender.Send(sendCtx, j.Phone, j.Body)
	switch {
	case err == nil:
		o.record(ctx, func(c context.Context) error { return o.store.SMSSent(c, j.ID, j.Attempts, o.sender.Name(), id) })
	case errors.Is(err, ErrRetryable) && j.Attempts < domain.MaxSMSAttempts:
		retryAt := o.now().Add(time.Duration(j.Attempts) * 20 * time.Second)
		o.record(ctx, func(c context.Context) error { return o.store.SMSRetry(c, j.ID, j.Attempts, retryAt, err.Error()) })
	default:
		if !errors.Is(err, ErrNotConfigured) {
			o.log.Warn("sms not delivered", "attempts", j.Attempts, "error", err)
		}
		o.record(ctx, func(c context.Context) error { return o.store.SMSFailed(c, j.ID, j.Attempts, err.Error()) })
	}
}
