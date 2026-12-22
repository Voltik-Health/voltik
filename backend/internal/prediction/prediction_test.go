package prediction

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"sync"
	"sync/atomic"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

type fakeStore struct {
	mu          sync.Mutex
	pctx        domain.PredictionContext
	predictions []domain.GlucosePrediction
	alerts      []domain.NewAlert
	deleted     []int64 // DeletePredictionsBefore answers, in order
}

func (f *fakeStore) LoadPredictionContext(context.Context, uuid.UUID) (domain.PredictionContext, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	return f.pctx, nil
}

func (f *fakeStore) CreatePrediction(_ context.Context, p domain.GlucosePrediction) (domain.GlucosePrediction, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	p.ID = int64(len(f.predictions) + 1)
	p.CreatedAt = time.Date(2026, 10, 16, 12, 0, 0, 0, time.UTC)
	f.predictions = append(f.predictions, p)
	return p, nil
}

func (f *fakeStore) LatestPrediction(_ context.Context, patientID uuid.UUID, since time.Time) (domain.GlucosePrediction, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	for i := len(f.predictions) - 1; i >= 0; i-- {
		if p := f.predictions[i]; p.PatientID == patientID && !p.CreatedAt.Before(since) {
			return p, nil
		}
	}
	return domain.GlucosePrediction{}, domain.ErrNotFound
}

func (f *fakeStore) RaiseAlert(_ context.Context, n domain.NewAlert, _ time.Time) (domain.Alert, bool, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	f.alerts = append(f.alerts, n)
	return domain.Alert{ID: uuid.New(), PatientID: n.PatientID, Type: n.Type}, true, nil
}

func (f *fakeStore) DeletePredictionsBefore(context.Context, time.Time, int) (int64, error) {
	f.mu.Lock()
	defer f.mu.Unlock()
	if len(f.deleted) == 0 {
		return 0, nil
	}
	n := f.deleted[0]
	f.deleted = f.deleted[1:]
	return n, nil
}

type fakeWaker struct{ count atomic.Int32 }

func (w *fakeWaker) Wake() { w.count.Add(1) }

var (
	now    = time.Date(2026, 10, 16, 12, 0, 0, 0, time.UTC)
	quiet  = slog.New(slog.NewTextHandler(io.Discard, nil))
	limits = domain.DefaultThresholds // 70-180, critical 55 / 250
)

// readings returns n readings 5 minutes apart, the newest at last, from first by step.
func readings(last time.Time, n, first, step int) []domain.GlucoseReading {
	out := make([]domain.GlucoseReading, n)
	for i := range out {
		out[i] = domain.GlucoseReading{MeasuredAt: last.Add(time.Duration(i-(n-1)) * 5 * time.Minute), ValueMgDl: first + step*i}
	}
	return out
}

// mlServer answers every /predict with resp and counts the calls.
func mlServer(t *testing.T, resp PredictResponse, calls *atomic.Int32, gate chan struct{}) *httptest.Server {
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		if calls != nil && calls.Add(1) == 1 && gate != nil {
			<-gate
		}
		_ = json.NewEncoder(w).Encode(resp)
	}))
	t.Cleanup(srv.Close)
	return srv
}

func TestBuildPredictRequest(t *testing.T) {
	t0 := time.Date(2026, 10, 16, 13, 30, 0, 0, time.UTC) // 14:30 in Lisbon (WEST)
	rs := readings(t0, 12, 130, -3)
	shortGap := append(append([]domain.GlucoseReading{}, rs[:5]...), rs[6:]...) // 10 minutes without a reading

	req, ok := BuildPredictRequest(domain.PredictionContext{
		Readings:     shortGap,
		CarbsEvents:  []domain.TimedValue{{At: t0.Add(-45 * time.Minute), Value: 32}, {At: t0.Add(-5 * time.Minute), Value: 1800}},
		InsulinDoses: []domain.TimedValue{{At: t0.Add(-30 * time.Minute), Value: 3}},
	})
	if !ok || len(req.CGM60m) != 12 || req.CGM60m[5] != float64(rs[5].ValueMgDl) {
		t.Fatalf("a 10-minute gap is interpolated: ok=%v grid=%v", ok, req.CGM60m)
	}
	if req.MinuteOfDay != 14*60+30 {
		t.Fatalf("minute_of_day = %d, want the time in Lisbon", req.MinuteOfDay)
	}
	if len(req.CarbsEvents) != 2 || req.CarbsEvents[0] != (CarbEvent{45, 32}) || req.CarbsEvents[1].Grams != maxEventCarbsG {
		t.Fatalf("carbs = %+v, want minutes before t0 and a mistyped 1800 g capped", req.CarbsEvents)
	}
	if len(req.InsulinEvents) != 1 || req.InsulinEvents[0] != (InsulinEvent{30, 3}) {
		t.Fatalf("insulin = %+v", req.InsulinEvents)
	}

	longGap := append(append([]domain.GlucoseReading{}, rs[:4]...), rs[7:]...) // 20 minutes
	if _, ok := BuildPredictRequest(domain.PredictionContext{Readings: longGap}); ok {
		t.Fatal("a 20-minute gap must not be interpolated")
	}
	// A Libre reads every 15 minutes, sometimes a few seconds late; training keeps it.
	var libre []domain.GlucoseReading
	for i := 4; i >= 0; i-- {
		libre = append(libre, domain.GlucoseReading{MeasuredAt: t0.Add(-time.Duration(i) * (15*time.Minute + 4*time.Second)), ValueMgDl: 120 - 5*i})
	}
	if _, ok := BuildPredictRequest(domain.PredictionContext{Readings: libre}); !ok {
		t.Fatal("readings 15 minutes 4 seconds apart must make a forecast")
	}
	if _, ok := BuildPredictRequest(domain.PredictionContext{Readings: rs[3:]}); ok {
		t.Fatal("less than an hour of readings must not make a forecast")
	}

	many := make([]domain.TimedValue, 100)
	for i := range many {
		many[i] = domain.TimedValue{At: t0.Add(time.Duration(i-99) * time.Minute), Value: 1}
	}
	req, _ = BuildPredictRequest(domain.PredictionContext{Readings: rs, CarbsEvents: many})
	if len(req.CarbsEvents) != maxEvents || req.CarbsEvents[maxEvents-1].MinutesAgo != 0 {
		t.Fatalf("keeps the newest %d events, got %d", maxEvents, len(req.CarbsEvents))
	}
}

func TestClientSendsNoIdentifiersAndChecksTheAnswer(t *testing.T) {
	var raw map[string]any
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		_ = json.Unmarshal(body, &raw)
		_ = json.NewEncoder(w).Encode(PredictResponse{PredictedMgDl: 95, CiLowMgDl: 81, CiHighMgDl: 112, ModelVersion: "v"})
	}))
	defer srv.Close()
	if _, err := NewClient(srv.URL).Predict(context.Background(), PredictRequest{CGM60m: make([]float64, 12)}); err != nil {
		t.Fatal(err)
	}
	for key := range raw {
		switch key {
		case "cgm_60m", "carbs_events", "insulin_events", "minute_of_day":
		default:
			t.Fatalf("unexpected field %q sent to the prediction service", key)
		}
	}

	bad := mlServer(t, PredictResponse{PredictedMgDl: 90, CiLowMgDl: 95, CiHighMgDl: 100, ModelVersion: "v"}, nil, nil)
	if _, err := NewClient(bad.URL).Predict(context.Background(), PredictRequest{}); err == nil {
		t.Fatal("an interval that does not hold the forecast must be refused")
	}

	slow := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		select {
		case <-r.Context().Done():
		case <-time.After(time.Second):
		}
	}))
	defer slow.Close()
	c := NewClient(slow.URL)
	c.http.Timeout = 40 * time.Millisecond
	if _, err := c.Predict(context.Background(), PredictRequest{}); err == nil {
		t.Fatal("a slow prediction service must time out")
	}
}

func TestPredictForPatient(t *testing.T) {
	pid := uuid.New()
	low := PredictResponse{PredictedMgDl: 72, CiLowMgDl: 52, CiHighMgDl: 90, ModelVersion: "v"}

	t.Run("warns while glucose is still in range", func(t *testing.T) {
		store := &fakeStore{pctx: domain.PredictionContext{Thresholds: limits, Readings: readings(now.Add(-2*time.Minute), 12, 130, -4)}}
		waker := &fakeWaker{}
		svc := NewService(context.Background(), store, NewClient(mlServer(t, low, nil, nil).URL), waker, quiet)
		svc.now = func() time.Time { return now }

		p, generated, err := svc.PredictForPatient(context.Background(), pid)
		if err != nil || !generated || p.PredictedRisk != domain.RiskImminentHypo || p.HorizonMinutes != 30 {
			t.Fatalf("p=%+v generated=%v err=%v", p, generated, err)
		}
		if p.BasedOnMeasuredAt == nil || !p.BasedOnMeasuredAt.Equal(now.Add(-2*time.Minute)) {
			t.Fatalf("based_on_measured_at = %v, want the newest reading", p.BasedOnMeasuredAt)
		}
		if len(store.alerts) != 1 || store.alerts[0].Type != domain.AlertPredictedLow || *store.alerts[0].SourcePredictionID != p.ID {
			t.Fatalf("alerts = %+v", store.alerts)
		}
		if waker.count.Load() != 1 {
			t.Fatal("the push outbox must be woken")
		}
	})

	t.Run("no warning once glucose is already low", func(t *testing.T) {
		store := &fakeStore{pctx: domain.PredictionContext{Thresholds: limits, Readings: readings(now, 12, 100, -3)}} // ends at 67
		svc := NewService(context.Background(), store, NewClient(mlServer(t, low, nil, nil).URL), nil, quiet)
		svc.now = func() time.Time { return now }
		if _, generated, err := svc.PredictForPatient(context.Background(), pid); err != nil || !generated || len(store.alerts) != 0 {
			t.Fatalf("generated=%v err=%v alerts=%v", generated, err, store.alerts)
		}
	})

	t.Run("no forecast from an old reading", func(t *testing.T) {
		store := &fakeStore{pctx: domain.PredictionContext{Thresholds: limits, Readings: readings(now.Add(-11*time.Minute), 12, 130, -4)}}
		svc := NewService(context.Background(), store, NewClient(mlServer(t, low, nil, nil).URL), nil, quiet)
		svc.now = func() time.Time { return now }
		if _, generated, err := svc.PredictForPatient(context.Background(), pid); err != nil || generated || len(store.alerts) != 0 {
			t.Fatalf("generated=%v err=%v", generated, err)
		}
	})
}

func TestReadingsArrivedRunsAgainForATriggerDuringAJob(t *testing.T) {
	pid := uuid.New()
	store := &fakeStore{pctx: domain.PredictionContext{Thresholds: limits, Readings: readings(now.Add(-time.Minute), 12, 120, 0)}}
	var calls atomic.Int32
	gate := make(chan struct{})
	srv := mlServer(t, PredictResponse{PredictedMgDl: 118, CiLowMgDl: 104, CiHighMgDl: 132, ModelVersion: "v"}, &calls, gate)
	svc := NewService(context.Background(), store, NewClient(srv.URL), nil, quiet)
	svc.now = func() time.Time { return now }

	upload, cancel := context.WithCancel(context.Background())
	svc.ReadingsArrived(upload, pid)
	cancel() // the upload finished before the forecast: the job goes on
	svc.ReadingsArrived(context.Background(), pid)
	svc.ReadingsArrived(context.Background(), pid) // two triggers during a job: one more run
	close(gate)
	svc.Wait()

	if calls.Load() != 2 || len(store.predictions) != 2 {
		t.Fatalf("calls = %d, predictions = %d, want 2 and 2", calls.Load(), len(store.predictions))
	}
}

func TestWithoutAPredictionServiceNothingRunsAndLatestStillAnswers(t *testing.T) {
	store := &fakeStore{}
	svc := NewService(context.Background(), store, nil, nil, quiet)
	svc.ReadingsArrived(context.Background(), uuid.New())
	svc.Wait()
	pid := uuid.New()
	if _, err := svc.Latest(context.Background(), domain.Account{PatientID: &pid}); !errors.Is(err, domain.ErrNotFound) {
		t.Fatalf("err = %v, want ErrNotFound (204)", err)
	}
	if _, err := svc.Latest(context.Background(), domain.Account{}); !errors.Is(err, domain.ErrPatientProfileNotFound) {
		t.Fatalf("err = %v, want ErrPatientProfileNotFound", err)
	}
}

func TestLatestServesOnlyRecentForecasts(t *testing.T) {
	pid := uuid.New()
	store := &fakeStore{predictions: []domain.GlucosePrediction{{ID: 1, PatientID: pid, CreatedAt: now.Add(-14 * time.Minute)}}}
	svc := NewService(context.Background(), store, nil, nil, quiet)
	svc.now = func() time.Time { return now }
	if p, err := svc.Latest(context.Background(), domain.Account{PatientID: &pid}); err != nil || p.ID != 1 {
		t.Fatalf("a 14-minute-old forecast is served: %v %v", p, err)
	}
	svc.now = func() time.Time { return now.Add(2 * time.Minute) }
	if _, err := svc.Latest(context.Background(), domain.Account{PatientID: &pid}); !errors.Is(err, domain.ErrNotFound) {
		t.Fatalf("a 16-minute-old forecast must not be served, err = %v", err)
	}
}

func TestPruneDeletesInBatches(t *testing.T) {
	store := &fakeStore{deleted: []int64{pruneBatch, pruneBatch, 7, 99}}
	NewService(context.Background(), store, nil, nil, quiet).Prune(context.Background())
	if len(store.deleted) != 1 {
		t.Fatalf("stops after the batch that was not full, left %v", store.deleted)
	}
}

// panickyStore panics the first time it is asked for a patient's data.
type panickyStore struct {
	*fakeStore
	calls atomic.Int32
}

func (p *panickyStore) LoadPredictionContext(ctx context.Context, id uuid.UUID) (domain.PredictionContext, error) {
	if p.calls.Add(1) == 1 {
		panic("unexpected")
	}
	return p.fakeStore.LoadPredictionContext(ctx, id)
}

func TestAPanicStopsOnlyThatForecast(t *testing.T) {
	pid := uuid.New()
	store := &panickyStore{fakeStore: &fakeStore{pctx: domain.PredictionContext{Thresholds: limits, Readings: readings(now.Add(-time.Minute), 12, 120, 0)}}}
	srv := mlServer(t, PredictResponse{PredictedMgDl: 118, CiLowMgDl: 104, CiHighMgDl: 132, ModelVersion: "v"}, nil, nil)
	svc := NewService(context.Background(), store, NewClient(srv.URL), nil, quiet)
	svc.now = func() time.Time { return now }

	svc.ReadingsArrived(context.Background(), pid) // panics: the API must keep running
	svc.Wait()
	svc.ReadingsArrived(context.Background(), pid) // the patient is not left blocked
	svc.Wait()

	if store.calls.Load() != 2 || len(store.predictions) != 1 {
		t.Fatalf("calls = %d, predictions = %d, want 2 and 1", store.calls.Load(), len(store.predictions))
	}
}

func TestAForecastUnderWayFinishesWhenTheAPIStops(t *testing.T) {
	pid := uuid.New()
	store := &fakeStore{pctx: domain.PredictionContext{Thresholds: limits, Readings: readings(now.Add(-time.Minute), 12, 130, -4)}}
	var calls atomic.Int32
	gate := make(chan struct{})
	srv := mlServer(t, PredictResponse{PredictedMgDl: 72, CiLowMgDl: 52, CiHighMgDl: 90, ModelVersion: "v"}, &calls, gate)
	root, stop := context.WithCancel(context.Background())
	svc := NewService(root, store, NewClient(srv.URL), nil, quiet)
	svc.now = func() time.Time { return now }

	svc.ReadingsArrived(context.Background(), pid)
	for calls.Load() == 0 {
		time.Sleep(time.Millisecond)
	}
	stop() // SIGTERM while the service is answering
	close(gate)
	svc.Wait()

	if len(store.predictions) != 1 || len(store.alerts) != 1 {
		t.Fatalf("predictions = %d, alerts = %d, want the forecast and its warning", len(store.predictions), len(store.alerts))
	}
}
