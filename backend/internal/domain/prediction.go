package domain

import (
	"time"

	"github.com/google/uuid"
)

// Risk levels persisted in glucose_predictions.predicted_risk (000001).
const (
	RiskNone          = "none"
	RiskImminentHypo  = "imminent_hypoglycemia"
	RiskImminentHyper = "imminent_hyperglycemia"
)

const (
	// DefaultPredictionHorizonMinutes is the forecast horizon of the prediction service (DVT-81).
	DefaultPredictionHorizonMinutes = 30
	// PredictionFreshFor is how long a forecast is served. After that the API answers
	// 204: a forecast must never be shown as current when the service stopped.
	PredictionFreshFor = 15 * time.Minute
	// PredictedLowMarginMgDl: the predicted-low risk starts when the lower end of the
	// 80% interval falls this far below the patient's target minimum. Chosen on
	// validation patients with at most 0.5 false alarms a day: ml/artifacts/metrics.json,
	// predicted_low_margin_mg_dl, and docs/prediction.md.
	PredictedLowMarginMgDl = 10
)

// GlucosePrediction is one 30-minute forecast stored in glucose_predictions.
type GlucosePrediction struct {
	ID                int64
	PatientID         uuid.UUID
	HorizonMinutes    int
	PredictedMgDl     int
	CiLowMgDl         int
	CiHighMgDl        int
	PredictedRisk     string
	ModelVersion      string
	BasedOnMeasuredAt *time.Time // the reading the forecast starts from (nil before 000006)
	CreatedAt         time.Time
}

// TargetTime is when the forecast is for.
func (p GlucosePrediction) TargetTime() time.Time {
	from := p.CreatedAt
	if p.BasedOnMeasuredAt != nil {
		from = *p.BasedOnMeasuredAt
	}
	return from.Add(time.Duration(p.HorizonMinutes) * time.Minute)
}

// PredictionContext holds what one forecast needs: the patient's limits, the last
// hour of sensor readings, and the meals and rapid-acting insulin before them.
type PredictionContext struct {
	Thresholds   Thresholds
	Readings     []GlucoseReading // sensor readings only, oldest first
	CarbsEvents  []TimedValue
	InsulinDoses []TimedValue
}

// TimedValue is an amount at a time: grams of carbohydrate or units of insulin.
type TimedValue struct {
	At    time.Time
	Value float64
}

// PredictionRiskFor classifies a forecast against the patient's limits. The risk of
// a low uses the lower end of the 80% interval: the point forecast alone almost never
// goes below range before the patient is already low (docs/prediction.md).
func PredictionRiskFor(predicted, ciLow int, t Thresholds) string {
	switch {
	case ciLow < t.TargetMin-PredictedLowMarginMgDl:
		return RiskImminentHypo
	case predicted >= t.CriticalHigh:
		return RiskImminentHyper
	default:
		return RiskNone
	}
}

// RaisesPredictedLow tells whether a forecast warns the patient. Only while glucose
// is still in or above range: once it is low, the warning comes too late and the
// critical_low alert and the hypo plan take over.
func RaisesPredictedLow(risk string, currentMgDl int, t Thresholds) bool {
	return risk == RiskImminentHypo && currentMgDl >= t.TargetMin
}
