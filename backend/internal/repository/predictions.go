package repository

import (
	"context"
	"errors"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"

	"github.com/voltik/voltik/backend/internal/domain"
)

const predictionColumns = `id, patient_id, horizon_minutes, predicted_mg_dl, ci_low_mg_dl, ci_high_mg_dl,
	predicted_risk, model_version, based_on_measured_at, created_at`

// Readings that feed a forecast: the sensor's, also when they come through a health
// platform. A fingerstick is a different measurement and would show as a jump.
const sensorReadings = `deleted_at IS NULL AND source <> '` + domain.SourceManual + `'`

func scanPrediction(row pgx.Row) (domain.GlucosePrediction, error) {
	var p domain.GlucosePrediction
	err := row.Scan(
		&p.ID, &p.PatientID, &p.HorizonMinutes, &p.PredictedMgDl, &p.CiLowMgDl, &p.CiHighMgDl,
		&p.PredictedRisk, &p.ModelVersion, &p.BasedOnMeasuredAt, &p.CreatedAt,
	)
	if errors.Is(err, pgx.ErrNoRows) {
		return p, domain.ErrNotFound
	}
	return p, err
}

// CreatePrediction stores one forecast.
func (s *Store) CreatePrediction(ctx context.Context, p domain.GlucosePrediction) (domain.GlucosePrediction, error) {
	return scanPrediction(s.pool.QueryRow(ctx, `
		INSERT INTO glucose_predictions (
			patient_id, horizon_minutes, predicted_mg_dl, ci_low_mg_dl, ci_high_mg_dl,
			predicted_risk, model_version, based_on_measured_at
		)
		VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
		RETURNING `+predictionColumns,
		p.PatientID, p.HorizonMinutes, p.PredictedMgDl, p.CiLowMgDl, p.CiHighMgDl,
		p.PredictedRisk, p.ModelVersion, p.BasedOnMeasuredAt,
	))
}

// LatestPrediction returns the newest forecast of the patient made at or after
// since, or domain.ErrNotFound.
func (s *Store) LatestPrediction(ctx context.Context, patientID uuid.UUID, since time.Time) (domain.GlucosePrediction, error) {
	return scanPrediction(s.pool.QueryRow(ctx, `
		SELECT `+predictionColumns+`
		  FROM glucose_predictions
		 WHERE patient_id = $1 AND created_at >= $2
		 ORDER BY created_at DESC, id DESC
		 LIMIT 1`,
		patientID, since,
	))
}

// DeletePredictionsBefore deletes up to limit forecasts made before the cutoff,
// except those an alert points to (deleting them would delete the alert).
func (s *Store) DeletePredictionsBefore(ctx context.Context, cutoff time.Time, limit int) (int64, error) {
	tag, err := s.pool.Exec(ctx, `
		DELETE FROM glucose_predictions
		 WHERE id IN (
		       SELECT gp.id FROM glucose_predictions gp
		        WHERE gp.created_at < $1
		          AND NOT EXISTS (SELECT 1 FROM alerts a WHERE a.source_prediction_id = gp.id)
		        LIMIT $2)`,
		cutoff, limit)
	return tag.RowsAffected(), err
}

// How far back the meals and rapid doses of a forecast go. The model counts events in
// 5-minute slots (ml/training/features.py), so its 120- and 240-minute windows hold
// events up to just under 125 and 245 minutes old; the service cuts the windows.
const (
	carbsLookback   = 125 * time.Minute
	insulinLookback = 245 * time.Minute
)

// LoadPredictionContext gathers what a forecast needs, anchored at the patient's
// latest sensor reading t0: the sensor readings of the 70 minutes up to t0, and the
// meals and rapid-acting insulin of the lookbacks above.
func (s *Store) LoadPredictionContext(ctx context.Context, patientID uuid.UUID) (domain.PredictionContext, error) {
	card, err := s.PatientCard(ctx, patientID)
	if err != nil {
		return domain.PredictionContext{}, err
	}
	latest, err := scanReading(s.pool.QueryRow(ctx, `SELECT `+readingColumns+` FROM glucose_readings
		 WHERE patient_id = $1 AND `+sensorReadings+` ORDER BY measured_at DESC, id DESC LIMIT 1`, patientID))
	if errors.Is(err, domain.ErrNotFound) {
		return domain.PredictionContext{Thresholds: card.Thresholds}, nil
	}
	if err != nil {
		return domain.PredictionContext{}, err
	}
	t0 := latest.MeasuredAt

	readings, err := collectReadings(s.pool.Query(ctx, `
		SELECT `+readingColumns+`
		  FROM glucose_readings
		 WHERE patient_id = $1 AND `+sensorReadings+`
		   AND measured_at >= $2 AND measured_at <= $3
		 ORDER BY measured_at ASC, id ASC`,
		patientID, t0.Add(-70*time.Minute), t0))
	if err != nil {
		return domain.PredictionContext{}, err
	}
	carbs, err := collectTimedValues(s.pool.Query(ctx, `
		SELECT eaten_at, total_carbs_g
		  FROM meals
		 WHERE patient_id = $1 AND deleted_at IS NULL AND status = 'eaten'
		   AND eaten_at >= $2 AND eaten_at <= $3 AND total_carbs_g > 0
		 ORDER BY eaten_at ASC`,
		patientID, t0.Add(-carbsLookback), t0))
	if err != nil {
		return domain.PredictionContext{}, err
	}
	insulin, err := collectTimedValues(s.pool.Query(ctx, `
		SELECT l.administered_at, l.dose_units
		  FROM insulin_logs l
		  JOIN insulin_types it ON it.id = l.insulin_type_id
		 WHERE l.patient_id = $1 AND l.deleted_at IS NULL
		   AND it.code IN ('rapid_bolus', 'ultra_rapid_bolus')
		   AND l.administered_at >= $2 AND l.administered_at <= $3 AND l.dose_units > 0
		 ORDER BY l.administered_at ASC`,
		patientID, t0.Add(-insulinLookback), t0))
	if err != nil {
		return domain.PredictionContext{}, err
	}
	return domain.PredictionContext{
		Thresholds:   card.Thresholds,
		Readings:     readings,
		CarbsEvents:  carbs,
		InsulinDoses: insulin,
	}, nil
}

func collectTimedValues(rows pgx.Rows, err error) ([]domain.TimedValue, error) {
	if err != nil {
		return nil, err
	}
	return pgx.CollectRows(rows, pgx.RowToStructByPos[domain.TimedValue])
}
