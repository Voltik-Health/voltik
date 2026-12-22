package sms

import (
	"context"
	"crypto/hmac"
	"crypto/sha1"
	"encoding/base64"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

func TestTwilioSignature(t *testing.T) {
	// The algorithm of https://www.twilio.com/docs/usage/webhooks/webhooks-security
	form := url.Values{"MessageSid": {"SM123"}, "MessageStatus": {"delivered"}, "AccountSid": {"AC1"}}
	full := "https://voltik-cgm-staging.duckdns.org/v1/webhooks/sms"
	mac := hmac.New(sha1.New, []byte("secret"))
	mac.Write([]byte(full + "AccountSidAC1" + "MessageSidSM123" + "MessageStatusdelivered"))
	sig := base64.StdEncoding.EncodeToString(mac.Sum(nil))
	if !ValidTwilioSignature("secret", full, form, sig) {
		t.Fatal("a valid signature was refused")
	}
	if ValidTwilioSignature("other", full, form, sig) || ValidTwilioSignature("secret", full+"?x=1", form, sig) {
		t.Fatal("a wrong signature was accepted")
	}
}

func TestTwilioSend(t *testing.T) {
	var got url.Values
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		user, pass, _ := r.BasicAuth()
		if r.URL.Path != "/2010-04-01/Accounts/AC1/Messages.json" || user != "AC1" || pass != "tok" {
			w.WriteHeader(http.StatusUnauthorized)
			return
		}
		_ = r.ParseForm()
		got = r.PostForm
		if got.Get("To") == "+351900000000" {
			w.WriteHeader(http.StatusBadRequest)
			_, _ = w.Write([]byte(`{"code":21211,"message":"The 'To' number +351900000000 is not a valid phone number."}`))
			return
		}
		if got.Get("To") == "+351911111111" {
			w.WriteHeader(http.StatusServiceUnavailable)
			return
		}
		w.WriteHeader(http.StatusCreated)
		_, _ = w.Write([]byte(`{"sid":"SM42","status":"queued"}`))
	}))
	defer srv.Close()
	tw := Twilio{AccountSID: "AC1", AuthToken: "tok", From: "Voltik", StatusCallback: "https://x/v1/webhooks/sms", BaseURL: srv.URL}

	id, err := tw.Send(context.Background(), "+351912345678", "Olá")
	if err != nil || id != "SM42" || got.Get("Body") != "Olá" || got.Get("From") != "Voltik" || got.Get("StatusCallback") == "" {
		t.Fatalf("send: %q %v %v", id, err, got)
	}
	_, err = tw.Send(context.Background(), "+351900000000", "x")
	if err == nil || errors.Is(err, ErrRetryable) {
		t.Fatalf("an invalid number is a permanent error: %v", err)
	}
	if strings.Contains(err.Error(), "351900000000") || !strings.Contains(err.Error(), "0000 is not a valid") {
		t.Fatalf("the number is masked before the error is logged or stored: %v", err)
	}
	if _, err := tw.Send(context.Background(), "+351911111111", "x"); !errors.Is(err, ErrRetryable) {
		t.Fatalf("a 503 is retried: %v", err)
	}
}

type fakeStore struct {
	jobs                []domain.SMSJob
	sent, failed, retry []uuid.UUID
	reasons             map[uuid.UUID]string
	released            []domain.SMSJob
}

func (f *fakeStore) ClaimSMSJobs(_ context.Context, _ time.Time, limit int) ([]domain.SMSJob, error) {
	n := min(limit, len(f.jobs))
	j := f.jobs[:n]
	f.jobs = f.jobs[n:]
	return j, nil
}
func (f *fakeStore) SMSSent(_ context.Context, id uuid.UUID, _ int, _, _ string) error {
	f.sent = append(f.sent, id)
	return nil
}
func (f *fakeStore) SMSRetry(_ context.Context, id uuid.UUID, _ int, _ time.Time, _ string) error {
	f.retry = append(f.retry, id)
	return nil
}
func (f *fakeStore) SMSFailed(_ context.Context, id uuid.UUID, _ int, reason string) error {
	f.failed = append(f.failed, id)
	if f.reasons == nil {
		f.reasons = map[uuid.UUID]string{}
	}
	f.reasons[id] = reason
	return nil
}
func (f *fakeStore) ReleaseSMSJobs(_ context.Context, jobs []domain.SMSJob) error {
	f.released = append(f.released, jobs...)
	return nil
}

type failing struct{ err error }

func (failing) Name() string                                           { return "failing" }
func (f failing) Send(context.Context, string, string) (string, error) { return "", f.err }

func TestOutboxRetriesOnlyTemporaryFailures(t *testing.T) {
	log := slog.New(slog.NewTextHandler(io.Discard, nil))
	first, last := domain.SMSJob{ID: uuid.New(), Phone: "+351912345678", Body: "x", Attempts: 1},
		domain.SMSJob{ID: uuid.New(), Phone: "+351912345678", Body: "x", Attempts: domain.MaxSMSAttempts}
	store := &fakeStore{jobs: []domain.SMSJob{first, last}}
	NewOutbox(store, failing{ErrRetryable}, log).Drain(context.Background())
	if len(store.retry) != 1 || store.retry[0] != first.ID || len(store.failed) != 1 || store.failed[0] != last.ID {
		t.Fatalf("retry %v failed %v", store.retry, store.failed)
	}

	store = &fakeStore{jobs: []domain.SMSJob{first}}
	NewOutbox(store, failing{errors.New("twilio 400 (code 21211)")}, log).Drain(context.Background())
	if len(store.retry) != 0 || len(store.failed) != 1 {
		t.Fatalf("a permanent error fails at once: retry %v failed %v", store.retry, store.failed)
	}
}

func TestOutboxWithoutProviderRecordsFailure(t *testing.T) {
	log := slog.New(slog.NewTextHandler(io.Discard, nil))
	job := domain.SMSJob{ID: uuid.New(), Phone: "+351912345678", Body: "x", Attempts: 1}
	store := &fakeStore{jobs: []domain.SMSJob{job}}
	NewOutbox(store, Log{Logger: log}, log).Drain(context.Background())
	if len(store.sent) != 0 || len(store.failed) != 1 || !strings.Contains(store.reasons[job.ID], "SMS_PROVIDER=log") {
		t.Fatalf("a text only written to the log was not sent: sent %v failed %v", store.sent, store.reasons)
	}
}

// A queue of notices to new contacts must not hold up the next step of an
// escalation: each Drain sends every escalation and a few notices.
func TestOutboxSendsEscalationsFirst(t *testing.T) {
	log := slog.New(slog.NewTextHandler(io.Discard, nil))
	store := &fakeStore{}
	for i := range 40 {
		store.jobs = append(store.jobs, domain.SMSJob{ID: uuid.New(), Phone: "+351912345678", Body: "x", Attempts: 1, Notice: i >= 7})
	}
	outbox := NewOutbox(store, accepting{}, log)
	outbox.Drain(context.Background())
	if n := len(store.sent); n < 7 || n > 10 {
		t.Fatalf("sent %d texts, want the 7 escalations and at most 3 notices", n)
	}
	before := len(store.sent)
	outbox.Drain(context.Background())
	if n := len(store.sent) - before; n == 0 || n > claimBatch {
		t.Fatalf("the next Drain sent %d notices, want at most %d", n, claimBatch)
	}
}

type accepting struct{}

func (accepting) Name() string                                         { return "accepting" }
func (accepting) Send(context.Context, string, string) (string, error) { return "SM1", nil }

func TestOutboxSkipsCancelledTexts(t *testing.T) {
	log := slog.New(slog.NewTextHandler(io.Discard, nil))
	job := domain.SMSJob{ID: uuid.New(), Phone: "+351912345678", Body: "x", Attempts: 1,
		Cancelled: "The alert was closed before the text was sent."}
	store := &fakeStore{jobs: []domain.SMSJob{job}}
	NewOutbox(store, failing{errors.New("must not be called")}, log).Drain(context.Background())
	if store.reasons[job.ID] != job.Cancelled {
		t.Fatalf("a cancelled text is not sent: %v", store.reasons)
	}
}

func TestOutboxGivesBackOnShutdown(t *testing.T) {
	log := slog.New(slog.NewTextHandler(io.Discard, nil))
	jobs := []domain.SMSJob{{ID: uuid.New(), Phone: "+351912345678", Body: "x", Attempts: 1},
		{ID: uuid.New(), Phone: "+351912345679", Body: "y", Attempts: 1}}
	store := &fakeStore{jobs: jobs}
	ctx, cancel := context.WithCancel(context.Background())
	NewOutbox(store, cancelling{cancel}, log).Drain(ctx)
	if len(store.sent) != 1 || store.sent[0] != jobs[0].ID || len(store.released) != 1 || store.released[0].ID != jobs[1].ID {
		t.Fatalf("sent %v released %v", store.sent, store.released)
	}
}

// cancelling stops the API while a text is on its way.
type cancelling struct{ cancel context.CancelFunc }

func (cancelling) Name() string { return "cancelling" }
func (c cancelling) Send(ctx context.Context, _, _ string) (string, error) {
	c.cancel()
	return "SM1", ctx.Err()
}

func TestMask(t *testing.T) {
	if got := mask("+351912345678"); got != "*********5678" {
		t.Fatalf("mask = %q", got)
	}
}
