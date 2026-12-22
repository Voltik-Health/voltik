package prediction

import (
	"context"
	"log/slog"
	"math"
	"runtime/debug"
	"sync"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/service"
)

const (
	cgmSteps    = 12
	cgmGridStep = 5 * time.Minute
	// Readings further apart than this are a sensor gap, not interpolated. Training
	// allows 15 minutes between 5-minute slots, and a reading is put in the slot that
	// ends at or after it, so two readings up to about 17.5 minutes apart can still be
	// 15 minutes apart on the grid: a Libre read every 15 minutes, a few seconds late.
	maxCGMGap = 15*time.Minute + cgmGridStep/2
	// The newest reading may be up to this old: the forecast is for its time + 30 min,
	// so at least 20 minutes are left to act. Older uploads (a phone back online with
	// last night's readings) make no forecast and raise no alert.
	maxReadingAge = 10 * time.Minute
	// The prediction service accepts at most these per request (ml/app/main.py), and
	// the model was trained with single entries up to these amounts.
	maxEvents       = 64
	maxEventCarbsG  = 300
	maxEventInsulin = 50
	maxJobs         = 8
	jobTimeout      = 4 * time.Second
	// Forecasts are kept a week (one per reading: about 288 a day per patient),
	// except those an alert points to, which live as long as the alert.
	keepFor    = 7 * 24 * time.Hour
	pruneBatch = 5000
)

// Store is what the prediction service needs from the database.
type Store interface {
	LoadPredictionContext(ctx context.Context, patientID uuid.UUID) (domain.PredictionContext, error)
	CreatePrediction(ctx context.Context, p domain.GlucosePrediction) (domain.GlucosePrediction, error)
	LatestPrediction(ctx context.Context, patientID uuid.UUID, since time.Time) (domain.GlucosePrediction, error)
	RaiseAlert(ctx context.Context, n domain.NewAlert, now time.Time) (domain.Alert, bool, error)
	DeletePredictionsBefore(ctx context.Context, cutoff time.Time, limit int) (int64, error)
}

// Predictor returns the 30-minute forecast and its 80% interval.
type Predictor interface {
	Predict(ctx context.Context, req PredictRequest) (PredictResponse, error)
}

// Service makes a forecast after new sensor readings arrive (SRS UC112), raises the
// predicted_low alert, and serves the latest forecast to the app.
type Service struct {
	rootCtx context.Context
	store   Store
	client  Predictor // nil: no prediction service configured, Latest still works
	alerts  service.Waker
	log     *slog.Logger
	now     func() time.Time

	mu      sync.Mutex
	running map[uuid.UUID]bool // a job runs for this patient; true: run once more after it
	jobs    chan struct{}
	wg      sync.WaitGroup
}

// NewService ties the background jobs to rootCtx, the lifetime of the API, so they
// outlive the upload that started them. client may be nil.
func NewService(rootCtx context.Context, store Store, client Predictor, alerts service.Waker, log *slog.Logger) *Service {
	return &Service{
		rootCtx: rootCtx,
		store:   store,
		client:  client,
		alerts:  alerts,
		log:     log,
		now:     func() time.Time { return time.Now().UTC() },
		running: map[uuid.UUID]bool{},
		jobs:    make(chan struct{}, maxJobs),
	}
}

// ReadingsArrived starts a forecast in the background and never blocks the upload
// (RNF09). A trigger that comes while the patient's job runs makes it run once more,
// so the newest reading always gets its forecast.
func (s *Service) ReadingsArrived(_ context.Context, patientID uuid.UUID) {
	if s.client == nil {
		return
	}
	s.mu.Lock()
	defer s.mu.Unlock()
	if _, busy := s.running[patientID]; busy {
		s.running[patientID] = true
		return
	}
	s.running[patientID] = false
	s.wg.Add(1)
	go s.run(patientID)
}

func (s *Service) run(patientID uuid.UUID) {
	defer s.wg.Done()
	for {
		select {
		case s.jobs <- struct{}{}:
		case <-s.rootCtx.Done():
			s.mu.Lock()
			delete(s.running, patientID)
			s.mu.Unlock()
			return
		}
		s.predictOnce(patientID)
		<-s.jobs

		s.mu.Lock()
		again := s.running[patientID]
		if !again {
			delete(s.running, patientID)
		} else {
			s.running[patientID] = false
		}
		s.mu.Unlock()
		if !again {
			return
		}
	}
}

// predictOnce makes one forecast. A panic is logged and stops only this forecast:
// the slot and the patient's entry in running are still released by run, so the
// API keeps working and the next reading gets its forecast. The forecast is not
// cut short when the API is stopping (Wait waits for it), so a saved forecast
// does not lose its alert.
func (s *Service) predictOnce(patientID uuid.UUID) {
	defer func() {
		if r := recover(); r != nil {
			s.log.Error("prediction panicked", "panic", r, "stack", string(debug.Stack()))
		}
	}()
	ctx, cancel := context.WithTimeout(context.WithoutCancel(s.rootCtx), jobTimeout)
	defer cancel()
	if _, _, err := s.PredictForPatient(ctx, patientID); err != nil {
		s.log.Warn("prediction failed", "error", err)
	}
}

// Wait blocks until the background forecasts finish (graceful shutdown).
func (s *Service) Wait() { s.wg.Wait() }

// Prune deletes the forecasts older than a week (the hourly prediction-pruning job).
func (s *Service) Prune(ctx context.Context) {
	cutoff := s.now().Add(-keepFor)
	for ctx.Err() == nil {
		n, err := s.store.DeletePredictionsBefore(ctx, cutoff, pruneBatch)
		if err != nil {
			s.log.Warn("prediction pruning failed", "error", err)
			return
		}
		if n < pruneBatch {
			return
		}
	}
}

// Latest returns the patient's forecast if it is recent, or domain.ErrNotFound.
func (s *Service) Latest(ctx context.Context, a domain.Account) (domain.GlucosePrediction, error) {
	if a.PatientID == nil {
		return domain.GlucosePrediction{}, domain.ErrPatientProfileNotFound
	}
	return s.store.LatestPrediction(ctx, *a.PatientID, s.now().Add(-domain.PredictionFreshFor))
}

// PredictForPatient makes one forecast for the patient's newest sensor reading.
// generated is false, without an error, when the readings are too few or too old.
func (s *Service) PredictForPatient(ctx context.Context, patientID uuid.UUID) (p domain.GlucosePrediction, generated bool, err error) {
	pctx, err := s.store.LoadPredictionContext(ctx, patientID)
	if err != nil || len(pctx.Readings) == 0 {
		return p, false, err
	}
	now := s.now()
	latest := pctx.Readings[len(pctx.Readings)-1]
	if now.Sub(latest.MeasuredAt) > maxReadingAge {
		return p, false, nil
	}
	req, ok := BuildPredictRequest(pctx)
	if !ok {
		return p, false, nil
	}
	resp, err := s.client.Predict(ctx, req)
	if err != nil {
		return p, false, err
	}

	risk := domain.PredictionRiskFor(resp.PredictedMgDl, resp.CiLowMgDl, pctx.Thresholds)
	basedOn := latest.MeasuredAt
	p, err = s.store.CreatePrediction(ctx, domain.GlucosePrediction{
		PatientID:         patientID,
		HorizonMinutes:    domain.DefaultPredictionHorizonMinutes,
		PredictedMgDl:     resp.PredictedMgDl,
		CiLowMgDl:         resp.CiLowMgDl,
		CiHighMgDl:        resp.CiHighMgDl,
		PredictedRisk:     risk,
		ModelVersion:      resp.ModelVersion,
		BasedOnMeasuredAt: &basedOn,
	})
	if err != nil {
		return p, false, err
	}

	if domain.RaisesPredictedLow(risk, latest.ValueMgDl, pctx.Thresholds) {
		_, created, err := s.store.RaiseAlert(ctx, domain.PredictedLowAlert(p, now), now)
		switch {
		case err != nil:
			s.log.Error("predicted_low alert not raised", "prediction_id", p.ID, "error", err)
		case created && s.alerts != nil:
			s.alerts.Wake()
		}
	}
	return p, true, nil
}

// BuildPredictRequest puts the last hour of readings (oldest first) on a 5-minute
// grid ending at the newest one, t0, and gives meals and insulin as minutes before
// t0. It holds no identifier. ok is false when the hour has a gap.
func BuildPredictRequest(pctx domain.PredictionContext) (PredictRequest, bool) {
	t0 := pctx.Readings[len(pctx.Readings)-1].MeasuredAt
	grid := make([]float64, cgmSteps)
	for i := range grid {
		v, ok := interpolateAt(pctx.Readings, t0.Add(time.Duration(i-(cgmSteps-1))*cgmGridStep))
		if !ok {
			return PredictRequest{}, false
		}
		grid[i] = v
	}
	local := t0.In(domain.Lisbon)
	return PredictRequest{
		CGM60m:        grid,
		CarbsEvents:   events(pctx.CarbsEvents, t0, maxEventCarbsG, func(m, v float64) CarbEvent { return CarbEvent{m, v} }),
		InsulinEvents: events(pctx.InsulinDoses, t0, maxEventInsulin, func(m, v float64) InsulinEvent { return InsulinEvent{m, v} }),
		MinuteOfDay:   local.Hour()*60 + local.Minute(),
	}, true
}

// events turns logged amounts (oldest first) into minutes before t0, keeping the
// newest maxEvents and capping each amount: one mistyped meal must not stop the
// forecasts of the patient.
func events[E any](in []domain.TimedValue, t0 time.Time, maxValue float64, mk func(minutesAgo, value float64) E) []E {
	if len(in) > maxEvents {
		in = in[len(in)-maxEvents:]
	}
	out := make([]E, 0, len(in))
	for _, ev := range in {
		out = append(out, mk(t0.Sub(ev.At).Minutes(), math.Min(ev.Value, maxValue)))
	}
	return out
}

// interpolateAt is the reading at target, interpolated between the readings around
// it when they are at most maxCGMGap apart. The oldest grid point may fall up to
// 2.5 minutes before the first reading, which then stands for it.
func interpolateAt(readings []domain.GlucoseReading, target time.Time) (float64, bool) {
	for i, r := range readings {
		switch {
		case r.MeasuredAt.Equal(target):
			return float64(r.ValueMgDl), true
		case r.MeasuredAt.After(target):
			if i == 0 {
				return float64(r.ValueMgDl), r.MeasuredAt.Sub(target) <= cgmGridStep/2
			}
			prev := readings[i-1]
			span := r.MeasuredAt.Sub(prev.MeasuredAt)
			if span > maxCGMGap {
				return 0, false
			}
			w := target.Sub(prev.MeasuredAt).Seconds() / span.Seconds()
			return float64(prev.ValueMgDl) + w*float64(r.ValueMgDl-prev.ValueMgDl), true
		}
	}
	return 0, false // after the newest reading: cannot happen, the grid ends at it
}
