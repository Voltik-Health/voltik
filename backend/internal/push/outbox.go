package push

import (
	"context"
	"errors"
	"fmt"
	"log/slog"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

// Store is what the outbox needs from the database. The writes of a push's
// result carry the attempt it was claimed with, so a worker whose lease
// expired changes nothing.
type Store interface {
	ClaimPushJobs(ctx context.Context, now time.Time, limit int) ([]domain.PushJob, error)
	PushSent(ctx context.Context, recipientID uuid.UUID, attempt int, providerID string) error
	PushRetry(ctx context.Context, recipientID uuid.UUID, attempt int, retryAt time.Time, reason string) error
	PushFailed(ctx context.Context, recipientID uuid.UUID, attempt int, reason string, escalate bool) error
	ReleasePushJobs(ctx context.Context, jobs []domain.PushJob) error
	ActiveTokens(ctx context.Context, userIDs []uuid.UUID) (map[uuid.UUID][]domain.PushToken, error)
	DeactivatePushToken(ctx context.Context, tokenID uuid.UUID) error
}

// Outbox sends the pending alert pushes of alert_recipients. Alerts are
// written to the database first and pushed afterwards, so a push that fails
// is retried and a restart loses nothing.
type Outbox struct {
	store  Store
	sender Sender
	log    *slog.Logger
	wake   chan struct{}
	now    func() time.Time
}

const (
	pollInterval = 2 * time.Second
	// Small batches: every push of a batch is sent well within its 2-minute lease.
	claimBatch    = 5
	sendTimeout   = 10 * time.Second
	recordTimeout = 5 * time.Second
)

func NewOutbox(store Store, sender Sender, log *slog.Logger) *Outbox {
	return &Outbox{store: store, sender: sender, log: log, wake: make(chan struct{}, 1), now: time.Now}
}

// Wake makes the outbox look for pushes now instead of at the next tick
// (called right after an alert is raised: RNF08 asks for less than a minute).
func (o *Outbox) Wake() {
	select {
	case o.wake <- struct{}{}:
	default:
	}
}

// Run sends pending pushes until ctx is cancelled. A panic is logged and the
// outbox keeps running: alerts must never stop being sent.
func (o *Outbox) Run(ctx context.Context) {
	ticker := time.NewTicker(pollInterval)
	defer ticker.Stop()
	for {
		select {
		case <-ctx.Done():
			return
		case <-ticker.C:
		case <-o.wake:
		}
		o.drainSafely(ctx)
	}
}

func (o *Outbox) drainSafely(ctx context.Context) {
	defer func() {
		if v := recover(); v != nil {
			o.log.Error("push outbox panicked", "panic", fmt.Sprint(v))
		}
	}()
	o.Drain(ctx)
}

// Drain sends every push that is due now. When ctx is cancelled (the API is
// stopping), the push being sent finishes and the others claimed are given
// back, so the next instance sends them at once.
func (o *Outbox) Drain(ctx context.Context) {
	for ctx.Err() == nil {
		jobs, err := o.store.ClaimPushJobs(ctx, o.now(), claimBatch)
		if err != nil {
			o.log.Warn("push outbox: could not read pending pushes", "error", err)
			return
		}
		for i, j := range jobs {
			if ctx.Err() != nil {
				o.record(ctx, func(c context.Context) error { return o.store.ReleasePushJobs(c, jobs[i:]) })
				return
			}
			o.send(ctx, j)
		}
		if len(jobs) < claimBatch {
			return
		}
	}
}

// record writes a result with its own deadline, even when ctx was cancelled
// meanwhile: otherwise the push would stay leased and be sent twice.
func (o *Outbox) record(ctx context.Context, write func(context.Context) error) {
	ctx, cancel := context.WithTimeout(context.WithoutCancel(ctx), recordTimeout)
	defer cancel()
	if err := write(ctx); err != nil {
		o.log.Warn("push outbox: could not record the result", "error", err)
	}
}

func (o *Outbox) send(ctx context.Context, j domain.PushJob) {
	fail := func(reason string, escalate bool) {
		o.record(ctx, func(c context.Context) error {
			return o.store.PushFailed(c, j.RecipientID, j.Attempts, reason, escalate)
		})
	}
	switch {
	case j.AckStatus != domain.AlertPending:
		fail("The alert was closed before the push was sent.", false)
		return
	case j.ForecastAt != nil && !o.now().Before(*j.ForecastAt):
		fail("The forecast time passed before the push was sent.", false)
		return
	case j.Access == "":
		fail("The person can no longer see the patient's alerts.", false)
		return
	case len(j.Tokens) == 0:
		fail("No active push token.", true)
		return
	}
	data := map[string]string{
		"type":         "alert",
		"alert_id":     j.AlertID.String(),
		"recipient_id": j.RecipientID.String(),
		"patient_id":   j.PatientID.String(),
		"alert_type":   j.AlertType,
		"severity":     j.Severity,
		"title":        j.Title,
		"body":         j.PushBody(),
	}
	delivery := Delivery{HighPriority: j.Severity == domain.SeverityCritical}
	if j.ForecastAt != nil {
		// It warns before a low, often at night: wake the phone. Once the forecast
		// time has passed the warning is useless, so a phone offline until then drops it.
		delivery = Delivery{HighPriority: true, TTL: j.ForecastAt.Sub(o.now())}
	}
	// A push already on its way finishes even if the API is stopping.
	sendCtx, cancel := context.WithTimeout(context.WithoutCancel(ctx), sendTimeout)
	defer cancel()
	var sentID string
	var lastErr error
	retry := false
	for _, t := range j.Tokens {
		id, err := o.sender.Send(sendCtx, t.Token, data, delivery)
		switch {
		case err == nil:
			if sentID == "" {
				sentID = id
			}
		case errors.Is(err, ErrInvalidToken):
			o.record(ctx, func(c context.Context) error { return o.store.DeactivatePushToken(c, t.ID) })
			lastErr = err
		case errors.Is(err, ErrRetryable):
			retry, lastErr = true, err
		default:
			lastErr = err
		}
	}
	switch {
	case sentID != "" || lastErr == nil:
		o.record(ctx, func(c context.Context) error { return o.store.PushSent(c, j.RecipientID, j.Attempts, sentID) })
	case retry && j.Attempts < domain.MaxPushAttempts:
		// UC009: exponential backoff, 1 s, 2 s, 4 s...
		retryAt := o.now().Add(time.Second << (j.Attempts - 1))
		o.record(ctx, func(c context.Context) error {
			return o.store.PushRetry(c, j.RecipientID, j.Attempts, retryAt, lastErr.Error())
		})
	default:
		fail(lastErr.Error(), true)
	}
}

// Notify sends an informative push (not an alert: a photo analysed, a report
// ready, an alert closed) to people's phones. Best effort: nothing is retried.
func (o *Outbox) Notify(ctx context.Context, userIDs []uuid.UUID, data map[string]string) {
	if len(userIDs) == 0 {
		return
	}
	ctx, cancel := context.WithTimeout(ctx, sendTimeout)
	defer cancel()
	tokens, err := o.store.ActiveTokens(ctx, userIDs)
	if err != nil {
		o.log.Warn("push: could not read the tokens", "error", err)
		return
	}
	for _, list := range tokens {
		for _, t := range list {
			_, err := o.sender.Send(ctx, t.Token, data, Delivery{})
			switch {
			case errors.Is(err, ErrInvalidToken):
				_ = o.store.DeactivatePushToken(ctx, t.ID)
			case errors.Is(err, ErrNotConfigured):
				return
			case err != nil:
				o.log.Warn("push: notification not sent", "type", data["type"], "error", err)
			}
		}
	}
}
