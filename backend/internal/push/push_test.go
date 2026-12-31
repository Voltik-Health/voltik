package push

import (
	"context"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

func TestClassify(t *testing.T) {
	tests := []struct {
		name   string
		status int
		body   string
		want   error
	}{
		{"unregistered", 404, `{"error":{"status":"NOT_FOUND","details":[{"errorCode":"UNREGISTERED"}]}}`, ErrInvalidToken},
		// A wrong project_id answers 404 for every token: the tokens must stay in use.
		{"wrong project", 404, `{"error":{"status":"NOT_FOUND","message":"Requested entity was not found."}}`, nil},
		{"bad token", 400, `{"error":{"status":"INVALID_ARGUMENT","message":"The registration token is not a valid FCM registration token"}}`, ErrInvalidToken},
		// A bad message is not a bad token: the token must stay in use.
		{"bad payload", 400, `{"error":{"status":"INVALID_ARGUMENT","message":"Invalid value at 'message.data[0].value'"}}`, nil},
		{"quota", 429, `{"error":{"status":"RESOURCE_EXHAUSTED","details":[{"errorCode":"QUOTA_EXCEEDED"}]}}`, ErrRetryable},
		{"unavailable", 503, `{"error":{"status":"UNAVAILABLE"}}`, ErrRetryable},
		{"sender mismatch", 403, `{"error":{"status":"PERMISSION_DENIED","details":[{"errorCode":"SENDER_ID_MISMATCH"}]}}`, nil},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			err := classify(tt.status, []byte(tt.body))
			switch {
			case tt.want == nil && (errors.Is(err, ErrInvalidToken) || errors.Is(err, ErrRetryable)):
				t.Fatalf("err = %v, want a permanent error", err)
			case tt.want != nil && !errors.Is(err, tt.want):
				t.Fatalf("err = %v, want %v", err, tt.want)
			}
		})
	}
}

type fakeStore struct {
	jobs        []domain.PushJob
	sent        map[uuid.UUID]string
	retried     map[uuid.UUID]time.Time
	failed      map[uuid.UUID]string
	escalated   map[uuid.UUID]bool
	attempts    map[uuid.UUID]int // the attempt each result was written with
	released    []domain.PushJob
	deactivated []uuid.UUID
}

func newFakeStore(jobs ...domain.PushJob) *fakeStore {
	return &fakeStore{jobs: jobs, sent: map[uuid.UUID]string{}, retried: map[uuid.UUID]time.Time{},
		failed: map[uuid.UUID]string{}, escalated: map[uuid.UUID]bool{}, attempts: map[uuid.UUID]int{}}
}

func (f *fakeStore) ClaimPushJobs(context.Context, time.Time, int) ([]domain.PushJob, error) {
	j := f.jobs
	f.jobs = nil
	return j, nil
}
func (f *fakeStore) PushSent(ctx context.Context, id uuid.UUID, attempt int, provider string) error {
	if ctx.Err() != nil {
		return ctx.Err()
	}
	f.sent[id], f.attempts[id] = provider, attempt
	return nil
}
func (f *fakeStore) PushRetry(ctx context.Context, id uuid.UUID, attempt int, at time.Time, _ string) error {
	if ctx.Err() != nil {
		return ctx.Err()
	}
	f.retried[id], f.attempts[id] = at, attempt
	return nil
}
func (f *fakeStore) PushFailed(ctx context.Context, id uuid.UUID, attempt int, reason string, escalate bool) error {
	if ctx.Err() != nil {
		return ctx.Err()
	}
	f.failed[id], f.escalated[id], f.attempts[id] = reason, escalate, attempt
	return nil
}
func (f *fakeStore) ReleasePushJobs(ctx context.Context, jobs []domain.PushJob) error {
	if ctx.Err() != nil {
		return ctx.Err()
	}
	f.released = append(f.released, jobs...)
	return nil
}
func (f *fakeStore) ActiveTokens(context.Context, []uuid.UUID) (map[uuid.UUID][]domain.PushToken, error) {
	return nil, nil
}
func (f *fakeStore) DeactivatePushToken(_ context.Context, id uuid.UUID) error {
	f.deactivated = append(f.deactivated, id)
	return nil
}

// fakeSender answers by token.
type fakeSender map[string]error

func (f fakeSender) Send(_ context.Context, token string, data map[string]string, d Delivery) (string, error) {
	if data["type"] != "alert" || data["recipient_id"] == "" {
		return "", errors.New("missing data")
	}
	if err := f[token]; err != nil {
		return "", err
	}
	return "projects/p/messages/" + token, nil
}

func job(severity string, attempts int, tokens ...string) domain.PushJob {
	j := domain.PushJob{RecipientID: uuid.New(), AlertID: uuid.New(), UserID: uuid.New(), Attempts: attempts,
		AlertType: domain.AlertCriticalLow, Severity: severity, Title: "Glicemia muito baixa", Message: "A glicemia está em 52 mg/dL.",
		AckStatus: domain.AlertPending, Access: domain.AccessPatient}
	j.PatientUserID = j.UserID
	for _, tk := range tokens {
		j.Tokens = append(j.Tokens, domain.PushToken{ID: uuid.New(), Token: tk})
	}
	return j
}

func TestOutboxSendsRetriesAndGivesUp(t *testing.T) {
	ok, dead, flaky, none, closed, exhausted := job("critical", 1, "good", "dead"), job("critical", 1, "dead"),
		job("critical", 1, "flaky"), job("critical", 1), job("critical", 1, "good"), job("critical", domain.MaxPushAttempts, "flaky")
	revoked := job("critical", 2, "good")
	closed.AckStatus = domain.AlertAcknowledged
	revoked.UserID, revoked.Access = uuid.New(), "" // a caregiver whose link was revoked
	store := newFakeStore(ok, dead, flaky, none, closed, exhausted, revoked)
	sender := fakeSender{"dead": ErrInvalidToken, "flaky": ErrRetryable}
	o := NewOutbox(store, sender, slog.New(slog.NewTextHandler(io.Discard, nil)))
	now := time.Date(2026, 11, 20, 10, 0, 0, 0, time.UTC)
	o.now = func() time.Time { return now }
	o.Drain(context.Background())

	if store.sent[ok.RecipientID] != "projects/p/messages/good" {
		t.Fatalf("one good token is enough: %v", store.sent)
	}
	if len(store.deactivated) != 2 {
		t.Fatalf("both dead tokens are deactivated: %v", store.deactivated)
	}
	if _, failed := store.failed[dead.RecipientID]; !failed {
		t.Fatal("a recipient whose only token is dead fails")
	}
	if at := store.retried[flaky.RecipientID]; !at.Equal(now.Add(time.Second)) {
		t.Fatalf("first retry after 1 s, got %v", at)
	}
	if store.failed[none.RecipientID] != "No active push token." || !store.escalated[none.RecipientID] {
		t.Fatalf("no tokens: %q, escalated %v", store.failed[none.RecipientID], store.escalated[none.RecipientID])
	}
	if _, failed := store.failed[closed.RecipientID]; !failed || store.escalated[closed.RecipientID] {
		t.Fatal("an alert closed before sending is not pushed, nor escalated")
	}
	if _, failed := store.failed[revoked.RecipientID]; !failed || store.escalated[revoked.RecipientID] {
		t.Fatal("a caregiver who no longer follows the patient gets nothing, and the alert is not escalated for it")
	}
	if _, failed := store.failed[exhausted.RecipientID]; !failed || !store.escalated[exhausted.RecipientID] {
		t.Fatal("after the last attempt the push fails and the alert is escalated")
	}
	if store.attempts[exhausted.RecipientID] != domain.MaxPushAttempts || store.attempts[ok.RecipientID] != 1 {
		t.Fatalf("each result is written with the attempt it was claimed with: %v", store.attempts)
	}
}

// cancellingSender cancels the API's context while a push is on its way,
// like a SIGTERM in the middle of a deployment.
type cancellingSender struct{ cancel context.CancelFunc }

func (c cancellingSender) Send(ctx context.Context, token string, _ map[string]string, _ Delivery) (string, error) {
	c.cancel()
	if ctx.Err() != nil {
		return "", ctx.Err()
	}
	return "projects/p/messages/" + token, nil
}

func TestOutboxStopsCleanly(t *testing.T) {
	first, second, third := job("critical", 1, "a"), job("critical", 1, "b"), job("critical", 2, "c")
	store := newFakeStore(first, second, third)
	ctx, cancel := context.WithCancel(context.Background())
	o := NewOutbox(store, cancellingSender{cancel}, slog.New(slog.NewTextHandler(io.Discard, nil)))
	o.Drain(ctx)

	if store.sent[first.RecipientID] != "projects/p/messages/a" {
		t.Fatalf("the push on its way is sent and recorded although the API is stopping: %v", store.sent)
	}
	if len(store.released) != 2 || store.released[0].RecipientID != second.RecipientID || store.released[1].RecipientID != third.RecipientID {
		t.Fatalf("the other claimed pushes are given back: %v", store.released)
	}
}

func TestPushBodyHidesValuesFromAlertsOnlyCaregivers(t *testing.T) {
	j := job("critical", 1, "t")
	if j.PushBody() != "A glicemia está em 52 mg/dL." {
		t.Fatalf("patient: %q", j.PushBody())
	}
	j.UserID, j.PatientName = uuid.New(), "Manuel Sousa"
	j.Access = domain.AccessAlertsAndValues
	if j.PushBody() != "Manuel Sousa: A glicemia está em 52 mg/dL." {
		t.Fatalf("caregiver with values: %q", j.PushBody())
	}
	j.Access = domain.AccessAlertsOnly
	if j.PushBody() != "Manuel Sousa: A glicemia está muito baixa." {
		t.Fatalf("caregiver with alerts_only: %q", j.PushBody())
	}
}

// A caregiver can follow several people: the push says who the alert is about.
func TestPushSaysWhichPatient(t *testing.T) {
	j := job("critical", 1, "t")
	j.UserID, j.PatientID, j.PatientName, j.Access = uuid.New(), uuid.New(), "Manuel Sousa", domain.AccessAlertsOnly
	sender := &recordingSender{}
	NewOutbox(newFakeStore(j), sender, slog.New(slog.NewTextHandler(io.Discard, nil))).Drain(context.Background())
	if len(sender.data) != 1 || sender.data[0]["patient_id"] != j.PatientID.String() || sender.data[0]["alert_id"] != j.AlertID.String() {
		t.Fatalf("data: %v", sender.data)
	}
}

func TestDisabledSender(t *testing.T) {
	if _, err := (Disabled{}).Send(context.Background(), "t", nil, Delivery{HighPriority: true}); !errors.Is(err, ErrNotConfigured) {
		t.Fatalf("err = %v", err)
	}
	_ = http.StatusOK
}

// recordingSender keeps how each message was sent.
type recordingSender struct {
	got  []Delivery
	data []map[string]string
}

func (r *recordingSender) Send(_ context.Context, _ string, data map[string]string, d Delivery) (string, error) {
	r.got, r.data = append(r.got, d), append(r.data, data)
	return "id", nil
}

func TestPredictedLowWakesThePhoneAndExpiresAtTheForecastTime(t *testing.T) {
	sender := &recordingSender{}
	store := newFakeStore()
	o := NewOutbox(store, sender, slog.New(slog.NewTextHandler(io.Discard, nil)))
	now := time.Date(2026, 12, 22, 3, 0, 0, 0, time.UTC)
	o.now = func() time.Time { return now }

	predicted := job(domain.SeverityWarning, 1, "a")
	predicted.AlertType = domain.AlertPredictedLow
	at := now.Add(20 * time.Minute) // the reading it starts from is 10 minutes old
	predicted.ForecastAt = &at
	o.send(context.Background(), predicted)
	o.send(context.Background(), job(domain.SeverityCritical, 1, "b"))
	o.send(context.Background(), job(domain.SeverityWarning, 1, "c"))

	want := []Delivery{{HighPriority: true, TTL: 20 * time.Minute}, {HighPriority: true}, {}}
	if len(sender.got) != 3 || sender.got[0] != want[0] || sender.got[1] != want[1] || sender.got[2] != want[2] {
		t.Fatalf("deliveries = %+v, want %+v", sender.got, want)
	}

	// A warning still queued when its time has passed (the API was down) is not sent
	late := job(domain.SeverityWarning, 1, "d")
	late.AlertType = domain.AlertPredictedLow
	gone := now.Add(-time.Second)
	late.ForecastAt = &gone
	o.send(context.Background(), late)
	if len(sender.got) != 3 {
		t.Fatal("a warning past its forecast time must not be sent")
	}
}
