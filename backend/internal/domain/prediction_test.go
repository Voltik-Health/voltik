package domain

import (
	"strings"
	"testing"
	"time"
)

func TestPredictionRiskFor(t *testing.T) {
	limits := DefaultThresholds // 70-180, critical 55 / 250
	tests := []struct {
		predicted, ciLow int
		want             string
	}{
		{110, 95, RiskNone},
		{85, 61, RiskNone},         // the interval stays within the margin
		{85, 59, RiskImminentHypo}, // a fall to 75 with a wide interval: warn
		{60, 45, RiskImminentHypo}, // the forecast itself is low
		{260, 230, RiskImminentHyper},
		{240, 59, RiskImminentHypo}, // a low risk wins over a high forecast
	}
	for _, tt := range tests {
		if got := PredictionRiskFor(tt.predicted, tt.ciLow, limits); got != tt.want {
			t.Errorf("PredictionRiskFor(%d, %d) = %s, want %s", tt.predicted, tt.ciLow, got, tt.want)
		}
	}
	custom := Thresholds{TargetMin: 80, TargetMax: 160, CriticalLow: 60, CriticalHigh: 250}
	if PredictionRiskFor(90, 69, custom) != RiskImminentHypo {
		t.Error("the margin follows the patient's own target minimum")
	}
}

func TestRaisesPredictedLowOnlyBeforeTheLow(t *testing.T) {
	limits := DefaultThresholds
	if !RaisesPredictedLow(RiskImminentHypo, 70, limits) || !RaisesPredictedLow(RiskImminentHypo, 140, limits) {
		t.Error("a risk of a low warns while glucose is still at or above the target minimum")
	}
	if RaisesPredictedLow(RiskImminentHypo, 69, limits) || RaisesPredictedLow(RiskNone, 120, limits) {
		t.Error("no warning once glucose is low, and none without the risk")
	}
}

func TestPredictedLowAlertGivesTheTimeOfTheForecast(t *testing.T) {
	based := time.Date(2026, 1, 15, 22, 52, 0, 0, time.UTC) // winter: Lisbon is UTC
	a := PredictedLowAlert(GlucosePrediction{ID: 7, HorizonMinutes: 30, PredictedMgDl: 72, CiLowMgDl: 52, CiHighMgDl: 90, BasedOnMeasuredAt: &based}, based.Add(time.Minute))
	if !strings.Contains(a.Message, "para as 23:22") || !strings.Contains(a.Message, "entre 52 e 90 mg/dL") {
		t.Fatalf("message = %q", a.Message)
	}
	if a.Type != AlertPredictedLow || a.Severity != SeverityWarning || a.Escalate || *a.SourcePredictionID != 7 {
		t.Fatalf("alert = %+v", a)
	}
	if strings.ContainsAny(*a.SuggestedAction, "0123456789") {
		t.Fatalf("no quantities in the advice: %q", *a.SuggestedAction)
	}
}
