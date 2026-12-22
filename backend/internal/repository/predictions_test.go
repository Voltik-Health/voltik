package repository_test

import (
	"errors"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
)

func TestPredictionContextAndForecasts(t *testing.T) {
	s := newStore(t)
	p := createPatient(t, s, createAccount(t, s, "google", "g-pred", nil).ID)
	t0 := time.Now().UTC().Truncate(time.Minute).Add(-2 * time.Minute)

	// 90 minutes of sensor readings, one from a health platform, a fingerstick and a deleted reading
	dbtest.Exec(t, `
		INSERT INTO glucose_readings (patient_id, measured_at, value_mg_dl, trend, source, idempotency_key)
		SELECT $1, $2::timestamptz - make_interval(mins => 5 * g), 120 + g, 'stable',
		       CASE WHEN g = 3 THEN 'health_connect_sync' ELSE 'cgm_sensor' END, 'cgm-' || g
		  FROM generate_series(0, 17) AS g`, p.ID, t0)
	dbtest.Exec(t, `INSERT INTO glucose_readings (patient_id, measured_at, value_mg_dl, trend, source, idempotency_key)
		VALUES ($1, $2, 60, 'stable', 'manual_fingerstick', 'finger'), ($1, $3, 300, 'stable', 'cgm_sensor', 'deleted')`,
		p.ID, t0.Add(time.Minute), t0.Add(-7*time.Minute))
	dbtest.Exec(t, `UPDATE glucose_readings SET deleted_at = now() WHERE idempotency_key = 'deleted'`)
	// Meals: eaten 30 min, 122 min (still in the model's 120-minute slot) and 3 h before, one planned; insulin: a rapid bolus, a basal dose, one too old
	dbtest.Exec(t, `
		INSERT INTO meals (patient_id, meal_type_id, meal_date, status, eaten_at, total_carbs_g)
		SELECT $1, (SELECT min(id) FROM meal_types), CURRENT_DATE, v.status, v.eaten_at, v.carbs
		  FROM (VALUES ('eaten', $2::timestamptz, 45), ('eaten', $3::timestamptz, 20), ('eaten', $4::timestamptz, 30),
		               ('planned', NULL, 60)) AS v (status, eaten_at, carbs)`,
		p.ID, t0.Add(-30*time.Minute), t0.Add(-3*time.Hour), t0.Add(-122*time.Minute))
	dbtest.Exec(t, `
		INSERT INTO insulin_logs (patient_id, insulin_type_id, dose_units, administered_at, reason)
		VALUES ($1, 1, 4.5, $2, 'meal'), ($1, 3, 18, $2, 'scheduled_basal'), ($1, 2, 2, $3, 'correction')`,
		p.ID, t0.Add(-25*time.Minute), t0.Add(-5*time.Hour))

	pctx, err := s.LoadPredictionContext(ctx, p.ID)
	if err != nil {
		t.Fatal(err)
	}
	if n := len(pctx.Readings); n != 15 { // t0-70 min .. t0, 5 minutes apart
		t.Fatalf("readings = %d, want the 15 sensor readings of the last 70 minutes", n)
	}
	last := pctx.Readings[len(pctx.Readings)-1]
	if !last.MeasuredAt.Equal(t0) || last.ValueMgDl != 120 {
		t.Fatalf("newest reading = %+v: the fingerstick after it is not a sensor reading", last)
	}
	for _, r := range pctx.Readings {
		if r.ValueMgDl == 300 || r.Source == domain.SourceManual {
			t.Fatalf("unexpected reading %+v", r)
		}
	}
	if len(pctx.CarbsEvents) != 2 || pctx.CarbsEvents[0].Value != 30 || pctx.CarbsEvents[1].Value != 45 {
		t.Fatalf("carbs = %+v, want the meals of the last 125 minutes, oldest first", pctx.CarbsEvents)
	}
	if len(pctx.InsulinDoses) != 1 || pctx.InsulinDoses[0].Value != 4.5 {
		t.Fatalf("insulin = %+v, want only the rapid bolus of the last 245 minutes", pctx.InsulinDoses)
	}
	if pctx.Thresholds != domain.DefaultThresholds {
		t.Fatalf("thresholds = %+v", pctx.Thresholds)
	}

	saved, err := s.CreatePrediction(ctx, domain.GlucosePrediction{
		PatientID: p.ID, HorizonMinutes: 30, PredictedMgDl: 80, CiLowMgDl: 58, CiHighMgDl: 96,
		PredictedRisk: domain.RiskImminentHypo, ModelVersion: "test", BasedOnMeasuredAt: &t0,
	})
	if err != nil || saved.BasedOnMeasuredAt == nil || !saved.BasedOnMeasuredAt.Equal(t0) {
		t.Fatalf("saved = %+v, %v", saved, err)
	}
	got, err := s.LatestPrediction(ctx, p.ID, time.Now().Add(-domain.PredictionFreshFor))
	if err != nil || got.ID != saved.ID {
		t.Fatalf("latest = %+v, %v", got, err)
	}
	if _, err := s.LatestPrediction(ctx, p.ID, time.Now().Add(time.Minute)); !errors.Is(err, domain.ErrNotFound) {
		t.Fatalf("a forecast older than since is not served, err = %v", err)
	}

	// The predicted_low alert is raised once in 30 minutes, for the patient
	now := time.Now()
	a, created, err := s.RaiseAlert(ctx, domain.PredictedLowAlert(saved, now), now)
	if err != nil || !created || a.Type != domain.AlertPredictedLow {
		t.Fatalf("alert = %+v created=%v err=%v", a, created, err)
	}
	again, _ := s.CreatePrediction(ctx, domain.GlucosePrediction{
		PatientID: p.ID, HorizonMinutes: 30, PredictedMgDl: 75, CiLowMgDl: 55, CiHighMgDl: 92,
		PredictedRisk: domain.RiskImminentHypo, ModelVersion: "test", BasedOnMeasuredAt: &t0,
	})
	if _, created, err := s.RaiseAlert(ctx, domain.PredictedLowAlert(again, now), now); err != nil || created {
		t.Fatalf("a second predicted_low within 30 minutes is not raised: created=%v err=%v", created, err)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM alert_recipients WHERE alert_id = $1`, a.ID); n != 2 {
		t.Fatalf("recipients = %d, want the patient's push and in-app rows", n)
	}

	// Pruning keeps the forecast an alert points to
	dbtest.Exec(t, `UPDATE glucose_predictions SET created_at = now() - interval '8 days'`)
	n, err := s.DeletePredictionsBefore(ctx, time.Now().Add(-7*24*time.Hour), 100)
	if err != nil || n != 1 {
		t.Fatalf("deleted %d, %v: want only the forecast without an alert", n, err)
	}
	// The pending warning moved to the newer forecast
	if left := dbtest.Count(t, `SELECT count(*) FROM glucose_predictions WHERE id = $1`, again.ID); left != 1 {
		t.Fatal("the forecast of an alert must stay")
	}
}

func TestForecastWarnings(t *testing.T) {
	s := newStore(t)
	now := time.Now().UTC().Truncate(time.Second)
	forecast := func(patientID uuid.UUID, basedOn time.Time) domain.GlucosePrediction {
		t.Helper()
		p, err := s.CreatePrediction(ctx, domain.GlucosePrediction{
			PatientID: patientID, HorizonMinutes: 30, PredictedMgDl: 72, CiLowMgDl: 52, CiHighMgDl: 90,
			PredictedRisk: domain.RiskImminentHypo, ModelVersion: "test", BasedOnMeasuredAt: &basedOn,
		})
		if err != nil {
			t.Fatal(err)
		}
		return p
	}

	// A pending critical_low of the last 30 minutes stops the warning (SRS UC115 A1)
	p := createPatient(t, s, createAccount(t, s, "google", "g-warn", nil).ID)
	dbtest.Exec(t, `INSERT INTO glucose_readings (patient_id, measured_at, value_mg_dl, trend, source, idempotency_key)
		VALUES ($1, $2, 50, 'falling', 'cgm_sensor', 'low')`, p.ID, now.Add(-5*time.Minute))
	readingID := int64(dbtest.Count(t, `SELECT id FROM glucose_readings WHERE idempotency_key = 'low'`))
	critical, _ := domain.CriticalAlertFor(domain.GlucoseReading{ID: readingID, PatientID: p.ID, MeasuredAt: now.Add(-5 * time.Minute), ValueMgDl: 50, Trend: "falling"}, domain.DefaultThresholds, now)
	low, created, err := s.RaiseAlert(ctx, critical, now)
	if err != nil || !created {
		t.Fatalf("critical_low: created=%v err=%v", created, err)
	}
	got, created, err := s.RaiseAlert(ctx, domain.PredictedLowAlert(forecast(p.ID, now), now), now)
	if err != nil || created || got.ID != low.ID || got.Message != low.Message {
		t.Fatalf("with a pending critical_low no warning is raised and its text stays: got=%+v created=%v err=%v", got, created, err)
	}

	// A warning marked as a false alarm still waits its 30 minutes
	dbtest.Exec(t, `UPDATE alerts SET ack_status = 'resolved', acknowledged_at = now(), next_escalation_at = NULL WHERE id = $1`, low.ID)
	warning, created, err := s.RaiseAlert(ctx, domain.PredictedLowAlert(forecast(p.ID, now), now), now)
	if err != nil || !created {
		t.Fatalf("once the critical_low is handled the warning comes: created=%v err=%v", created, err)
	}
	dbtest.Exec(t, `UPDATE alerts SET ack_status = 'dismissed', acknowledged_at = now() WHERE id = $1`, warning.ID)
	if _, created, err := s.RaiseAlert(ctx, domain.PredictedLowAlert(forecast(p.ID, now), now), now); err != nil || created {
		t.Fatalf("a dismissed warning still counts for 30 minutes: created=%v err=%v", created, err)
	}

	// A warning nobody handled is closed once its forecast time has passed; its push
	// carries that time so it expires with it
	q := createPatient(t, s, createAccount(t, s, "google", "g-past", nil).ID)
	past, created, err := s.RaiseAlert(ctx, domain.PredictedLowAlert(forecast(q.ID, now.Add(-20*time.Minute)), now), now)
	if err != nil || !created {
		t.Fatalf("created=%v err=%v", created, err)
	}
	jobs, err := s.ClaimPushJobs(ctx, now, 100)
	if err != nil {
		t.Fatal(err)
	}
	found := false
	for _, j := range jobs {
		if j.AlertID == past.ID {
			found = true
			if j.ForecastAt == nil || !j.ForecastAt.Equal(now.Add(10*time.Minute)) {
				t.Fatalf("forecast time = %v, want the reading + 30 minutes", j.ForecastAt)
			}
		}
	}
	if !found {
		t.Fatal("the warning's push was not claimed")
	}
	if closed, err := s.CloseForecastAlerts(ctx, now); err != nil || len(closed) != 0 {
		t.Fatalf("before its time the warning stays pending: closed=%v err=%v", closed, err)
	}
	closed, err := s.CloseForecastAlerts(ctx, now.Add(11*time.Minute))
	if err != nil || len(closed) != 1 || closed[0] != past.ID {
		t.Fatalf("closed = %v, err = %v, want the past warning only", closed, err)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts WHERE id = $1 AND ack_status = 'resolved'`, past.ID); n != 1 {
		t.Fatal("the past warning must be resolved")
	}

	// A newer forecast updates the text of a pending warning, and the time it closes at
	r := createPatient(t, s, createAccount(t, s, "google", "g-newer", nil).ID)
	first, _, err := s.RaiseAlert(ctx, domain.PredictedLowAlert(forecast(r.ID, now), now), now)
	if err != nil {
		t.Fatal(err)
	}
	later := now.Add(20 * time.Minute)
	if _, created, err := s.RaiseAlert(ctx, domain.PredictedLowAlert(forecast(r.ID, later), later), later); err != nil || created {
		t.Fatalf("created=%v err=%v, want the pending warning updated", created, err)
	}
	if closed, err := s.CloseForecastAlerts(ctx, now.Add(31*time.Minute)); err != nil || len(closed) != 0 {
		t.Fatalf("closed = %v, err = %v: its text shows the newer forecast's time", closed, err)
	}
	if closed, err := s.CloseForecastAlerts(ctx, now.Add(51*time.Minute)); err != nil || len(closed) != 1 || closed[0] != first.ID {
		t.Fatalf("closed = %v, err = %v, want the warning after the newer time", closed, err)
	}
}
