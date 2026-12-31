package iris

import (
	"context"
	"errors"
	"fmt"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

// Data is everything the AI model gets to know about a patient (RNF06). It has
// only numbers, fixed codes and relative times: never names, emails, ids, the
// birth date, brands, food names or anything else a person typed. Whatever is
// added here leaves the server, so keep it that way: TestNothingIdentifiesThePatient
// checks what is really sent.
type Data struct {
	TargetMin        int           `json:"target_min_mg_dl"`
	TargetMax        int           `json:"target_max_mg_dl"`
	Latest           *Reading      `json:"latest_reading,omitempty"`
	LastLow          *Reading      `json:"last_value_below_target,omitempty"`
	Forecast         *Forecast     `json:"forecast,omitempty"`
	Last24h          *Period       `json:"last_24_hours,omitempty"`
	Last7Days        *Period       `json:"last_7_days,omitempty"`
	DayProfile       []Block       `json:"last_7_days_by_time_of_day,omitempty"`
	Meals            []Meal        `json:"meals_last_24_hours,omitempty"`
	Insulin          []InsulinDose `json:"insulin_already_taken_last_24_hours,omitempty"`
	Activity         []Activity    `json:"physical_activity_last_24_hours,omitempty"`
	NextConsultation string        `json:"next_consultation,omitempty"`
}

type Reading struct {
	MgDl  int    `json:"mg_dl"`
	Trend string `json:"trend,omitempty"`
	When  string `json:"when"`
}

type Forecast struct {
	MgDl     int    `json:"mg_dl"`
	LowMgDl  int    `json:"interval_low_mg_dl"`
	HighMgDl int    `json:"interval_high_mg_dl"`
	Risk     string `json:"risk"`
	For      string `json:"for"`
}

type Period struct {
	MeanMgDl      int     `json:"mean_mg_dl"`
	MinMgDl       int     `json:"min_mg_dl"`
	MaxMgDl       int     `json:"max_mg_dl"`
	InRange       float64 `json:"percent_time_70_to_180"`
	BelowRange    float64 `json:"percent_time_below_70"`
	AboveRange    float64 `json:"percent_time_above_180"`
	InTarget      float64 `json:"percent_time_in_personal_target"`
	HypoEpisodes  int     `json:"low_episodes"`
	HyperEpisodes int     `json:"high_episodes"`
	Coverage      float64 `json:"percent_of_time_with_data"`
	ActiveMinutes int     `json:"active_minutes"`
}

type Block struct {
	Block       string `json:"time_of_day"`
	WeekdayMean *int   `json:"weekday_mean_mg_dl,omitempty"`
	WeekendMean *int   `json:"weekend_mean_mg_dl,omitempty"`
}

type Meal struct {
	Type   string  `json:"type"`
	CarbsG float64 `json:"carbs_g"`
	When   string  `json:"when"`
}

type InsulinDose struct {
	Type  string  `json:"type"`
	Units float64 `json:"units"`
	When  string  `json:"when"`
}

type Activity struct {
	Intensity string `json:"intensity"`
	Minutes   int    `json:"minutes"`
	When      string `json:"when"`
}

const day = 24 * time.Hour

// weekData is what stays true the whole day: the target and the last 7 days.
// It is all that the tip of the day gets, because the tip is still on the
// screen hours after it is written.
func (s *Service) weekData(ctx context.Context, patientID uuid.UUID, t domain.Thresholds, now time.Time) (Data, []domain.Point, error) {
	d := Data{TargetMin: t.TargetMin, TargetMax: t.TargetMax}
	points, err := s.store.ReadingPoints(ctx, patientID, now.Add(-7*day), now)
	if err != nil {
		return d, nil, err
	}
	if d.Last7Days, err = s.period(ctx, patientID, points, now.Add(-7*day), now, t); err != nil {
		return d, nil, err
	}
	for _, p := range domain.Profile(points, t) {
		if p.ReadingsCount > 0 {
			d.DayProfile = append(d.DayProfile, Block{Block: p.Block, WeekdayMean: p.WeekdayMean, WeekendMean: p.WeekendMean})
		}
	}
	return d, points, nil
}

// buildData gathers the anonymous context of a question: weekData, the last 24
// hours, the forecast of DVT-81 when it is recent and the date of the next
// consultation.
func (s *Service) buildData(ctx context.Context, patientID uuid.UUID, t domain.Thresholds, now time.Time) (Data, error) {
	d, points, err := s.weekData(ctx, patientID, t, now)
	if err != nil {
		return d, err
	}
	latest, err := s.store.LatestReading(ctx, patientID)
	if err != nil && !errors.Is(err, domain.ErrNotFound) {
		return d, err
	}
	if err == nil && now.Sub(latest.MeasuredAt) < day {
		d.Latest = &Reading{MgDl: latest.ValueMgDl, Trend: latest.Trend, When: ago(now.Sub(latest.MeasuredAt))}
	}
	var lastLow domain.Point
	for _, p := range points {
		if p.Value < t.TargetMin && p.At.After(lastLow.At) {
			lastLow = p
		}
	}
	if !lastLow.At.IsZero() {
		d.LastLow = &Reading{MgDl: lastLow.Value, When: ago(now.Sub(lastLow.At))}
	}
	if d.Last24h, err = s.period(ctx, patientID, points, now.Add(-day), now, t); err != nil {
		return d, err
	}

	forecast, err := s.store.LatestPrediction(ctx, patientID, now.Add(-domain.PredictionFreshFor))
	if err != nil && !errors.Is(err, domain.ErrNotFound) {
		return d, err
	}
	if err == nil && forecast.TargetTime().After(now) {
		d.Forecast = &Forecast{MgDl: forecast.PredictedMgDl, LowMgDl: forecast.CiLowMgDl, HighMgDl: forecast.CiHighMgDl,
			Risk: forecast.PredictedRisk, For: fmt.Sprintf("daqui a %d min", int(forecast.TargetTime().Sub(now).Minutes())+1)}
	}

	meals, err := s.store.ListMeals(ctx, patientID, domain.LisbonDate(now.Add(-day)), domain.LisbonDate(now))
	if err != nil {
		return d, err
	}
	for _, m := range meals {
		if m.EatenAt != nil && !m.EatenAt.Before(now.Add(-day)) && !m.EatenAt.After(now) {
			d.Meals = append(d.Meals, Meal{Type: m.MealType, CarbsG: m.TotalCarbsG, When: ago(now.Sub(*m.EatenAt))})
		}
	}
	insulin, _, err := s.store.ListInsulinLogs(ctx, patientID, now.Add(-day), now)
	if err != nil {
		return d, err
	}
	for _, l := range insulin {
		d.Insulin = append(d.Insulin, InsulinDose{Type: l.InsulinType, Units: l.DoseUnits, When: ago(now.Sub(l.AdministeredAt))})
	}
	activities, err := s.store.ListActivities(ctx, patientID, now.Add(-day), now)
	if err != nil {
		return d, err
	}
	for _, a := range activities {
		d.Activity = append(d.Activity, Activity{Intensity: a.Intensity, Minutes: a.DurationMinutes, When: ago(now.Sub(a.StartedAt))})
	}

	next, err := s.store.NextPatientConsultation(ctx, patientID, now)
	if err != nil {
		return d, err
	}
	if next != nil {
		date := domain.LisbonDate(*next)
		switch days := int(date.Sub(domain.LisbonDate(now)) / day); days {
		case 0:
			d.NextConsultation = "hoje"
		case 1:
			d.NextConsultation = "amanhã"
		default:
			d.NextConsultation = fmt.Sprintf("daqui a %d dias (%s)", days, date.Format(time.DateOnly))
		}
	}
	return d, nil
}

// period is nil when there are no readings in it.
func (s *Service) period(ctx context.Context, patientID uuid.UUID, points []domain.Point, from, to time.Time, t domain.Thresholds) (*Period, error) {
	active, err := s.store.ActiveMinutes(ctx, patientID, from, to)
	if err != nil {
		return nil, err
	}
	st := domain.ComputeStats(points, from, to, t, active)
	if st.ReadingsCount == 0 {
		return nil, nil
	}
	p := &Period{MeanMgDl: *st.MeanMgDl, InRange: *st.TimeInRange, BelowRange: *st.TimeBelowRange, AboveRange: *st.TimeAboveRange,
		InTarget: *st.TimeInTarget, HypoEpisodes: st.HypoEpisodes, HyperEpisodes: st.HyperEpisodes, Coverage: st.CoveragePercent,
		ActiveMinutes: active, MinMgDl: domain.MaxGlucoseMgDl}
	for _, r := range points {
		if !r.At.Before(from) && r.At.Before(to) {
			p.MinMgDl, p.MaxMgDl = min(p.MinMgDl, r.Value), max(p.MaxMgDl, r.Value)
		}
	}
	return p, nil
}

// ago tells how long ago something was: clock times would say more about the
// person than Iris needs.
func ago(d time.Duration) string {
	switch {
	case d < time.Minute:
		return "agora"
	case d < time.Hour:
		return fmt.Sprintf("há %d min", int(d.Minutes()))
	case d < 2*day:
		return fmt.Sprintf("há %d h", int(d.Hours()))
	default:
		return fmt.Sprintf("há %d dias", int(d/day))
	}
}
