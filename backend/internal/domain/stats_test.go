package domain

import (
	"math"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"
)

func TestValidateReportPeriod(t *testing.T) {
	today := time.Date(2026, 12, 21, 0, 0, 0, 0, time.UTC)
	ago := func(days int) time.Time { return today.AddDate(0, 0, -days) }
	var missing time.Time
	for _, c := range []struct {
		name       string
		period     string
		start, end time.Time
		want       string // the fields that break a rule
	}{
		{"one day", PeriodDay, today, today, ""},
		{"90 days", PeriodCustom, ago(89), today, ""},
		{"91 days", PeriodCustom, ago(90), today, "end_date"},
		{"upside down", PeriodCustom, today, ago(1), "end_date"},
		{"tomorrow", PeriodDay, today, ago(-1), "end_date"},
		{"unknown period", "year", today, today, "period_type"},
		{"no dates", PeriodWeek, missing, missing, "start_date,end_date"},
		{"no start", PeriodWeek, missing, today, "start_date"},
		{"no end", PeriodWeek, today, missing, "end_date"},
	} {
		err := ValidateReportPeriod(c.period, c.start, c.end, today)
		got := ""
		if err != nil {
			got = strings.Join(fields(t, err), ",")
		}
		if got != c.want {
			t.Errorf("%s: fields = %q, want %q", c.name, got, c.want)
		}
	}
}

var t0 = time.Date(2026, 10, 9, 0, 0, 0, 0, time.UTC)

// every5 returns readings every 5 minutes from t0 with the given values.
func every5(values ...int) []Point {
	out := make([]Point, len(values))
	for i, v := range values {
		out[i] = Point{At: t0.Add(time.Duration(i) * 5 * time.Minute), Value: v}
	}
	return out
}

func repeat(v, n int) []int {
	out := make([]int, n)
	for i := range out {
		out[i] = v
	}
	return out
}

func TestComputeStatsSplitsTheTimeAndAddsUpTo100(t *testing.T) {
	// 1 hour: 6 readings below 70, 3 above 180, 3 in range
	values := append(append(repeat(60, 6), repeat(200, 3)...), repeat(120, 3)...)
	s := ComputeStats(every5(values...), t0, t0.Add(time.Hour), DefaultThresholds, 0)
	if *s.TimeBelowRange != 50 || *s.TimeAboveRange != 25 || *s.TimeInRange != 25 {
		t.Fatalf("TBR/TAR/TIR = %v/%v/%v, want 50/25/25", *s.TimeBelowRange, *s.TimeAboveRange, *s.TimeInRange)
	}
	if s.ReadingsCount != 12 || s.CoveragePercent != 100 || s.LowCoverage {
		t.Fatalf("count %d, coverage %v", s.ReadingsCount, s.CoveragePercent)
	}
	if s.HypoEpisodes != 1 || s.HyperEpisodes != 1 {
		t.Fatalf("episodes hypo %d hyper %d, want 1 and 1", s.HypoEpisodes, s.HyperEpisodes)
	}
	if *s.TimeBelow54 != 0 || *s.TimeAbove250 != 0 || *s.TimeInTarget != 25 {
		t.Fatalf("below 54 %v, above 250 %v, in target %v", *s.TimeBelow54, *s.TimeAbove250, *s.TimeInTarget)
	}
}

func TestComputeStatsLevelTwoBands(t *testing.T) {
	// 25 minutes: 50, 60, 260, 200, 120
	s := ComputeStats(every5(50, 60, 260, 200, 120), t0, t0.Add(25*time.Minute), DefaultThresholds, 0)
	if *s.TimeBelowRange != 40 || *s.TimeBelow54 != 20 || *s.TimeAboveRange != 40 || *s.TimeAbove250 != 20 || *s.TimeInRange != 20 {
		t.Fatalf("TBR %v (<54 %v), TAR %v (>250 %v), TIR %v", *s.TimeBelowRange, *s.TimeBelow54, *s.TimeAboveRange, *s.TimeAbove250, *s.TimeInRange)
	}
}

func TestComputeStatsMeanVariabilityAndGMI(t *testing.T) {
	s := ComputeStats(every5(100, 200, 100, 200), t0, t0.Add(20*time.Minute), DefaultThresholds, 45)
	if *s.MeanMgDl != 150 || *s.StdDevMgDl != 50 {
		t.Fatalf("mean %d sd %v", *s.MeanMgDl, *s.StdDevMgDl)
	}
	if *s.CoefficientOfVar != 33.3 {
		t.Fatalf("CV = %v, want 33.3", *s.CoefficientOfVar)
	}
	if s.GMIPercent != nil {
		t.Fatalf("no GMI for 20 minutes: %v", *s.GMIPercent)
	}
	if s.ActiveMinutes != 45 {
		t.Fatalf("active minutes = %d", s.ActiveMinutes)
	}
}

func TestGMINeedsFourteenDaysWithData(t *testing.T) {
	days := func(n int, everyMinutes time.Duration) []Point {
		var out []Point
		for at := t0; at.Before(t0.Add(time.Duration(n) * 24 * time.Hour)); at = at.Add(everyMinutes) {
			out = append(out, Point{At: at, Value: 150})
		}
		return out
	}
	s := ComputeStats(days(14, 5*time.Minute), t0, t0.Add(14*24*time.Hour), DefaultThresholds, 0)
	if want := math.Round((3.31+0.02392*150)*100) / 100; s.GMIPercent == nil || *s.GMIPercent != want {
		t.Fatalf("GMI over 14 full days = %v, want %v", s.GMIPercent, want)
	}
	if s := ComputeStats(days(13, 5*time.Minute), t0, t0.Add(13*24*time.Hour), DefaultThresholds, 0); s.GMIPercent != nil {
		t.Fatal("no GMI for 13 days")
	}
	if s := ComputeStats(days(14, 15*time.Minute), t0, t0.Add(14*24*time.Hour), DefaultThresholds, 0); s.GMIPercent != nil || !s.LowCoverage {
		t.Fatalf("no GMI with a third of the data: coverage %v", s.CoveragePercent)
	}
}

func TestComputeStatsUsesTheConsensusBandsAndThePatientsTarget(t *testing.T) {
	limits := Thresholds{TargetMin: 80, TargetMax: 140, CriticalLow: 60, CriticalHigh: 250}
	s := ComputeStats(every5(75, 100, 150, 100), t0, t0.Add(20*time.Minute), limits, 0)
	if *s.TimeInRange != 100 || *s.TimeBelowRange != 0 || *s.TimeAboveRange != 0 {
		t.Fatalf("75 and 150 are inside 70-180: TIR %v TBR %v TAR %v", *s.TimeInRange, *s.TimeBelowRange, *s.TimeAboveRange)
	}
	if s.TargetMin != 80 || s.TargetMax != 140 || *s.TimeInTarget != 50 {
		t.Fatalf("time in the patient's 80-140 target = %v, want 50", *s.TimeInTarget)
	}
}

func TestComputeStatsWithoutReadings(t *testing.T) {
	s := ComputeStats(nil, t0, t0.Add(24*time.Hour), DefaultThresholds, 0)
	if s.TimeInRange != nil || s.MeanMgDl != nil || s.ReadingsCount != 0 || s.CoveragePercent != 0 || !s.LowCoverage {
		t.Fatalf("stats without data: %+v", s)
	}
}

func TestComputeStatsWeighsDenseReadingsByTime(t *testing.T) {
	// Juggluco sends one reading a minute: 10 low readings in 10 minutes
	// weigh as much as 2 readings of a 5-minute CGM.
	var points []Point
	for i := 0; i < 10; i++ {
		points = append(points, Point{At: t0.Add(time.Duration(i) * time.Minute), Value: 60})
	}
	points = append(points, Point{At: t0.Add(10 * time.Minute), Value: 120}, Point{At: t0.Add(15 * time.Minute), Value: 120})
	s := ComputeStats(points, t0, t0.Add(20*time.Minute), DefaultThresholds, 0)
	if *s.TimeBelowRange != 50 {
		t.Fatalf("TBR = %v, want 50 (10 of 20 minutes)", *s.TimeBelowRange)
	}
}

func TestEpisodesNeedFifteenMinutes(t *testing.T) {
	tests := []struct {
		name   string
		values []int
		want   int
	}{
		{"10 minutes below is not an episode", []int{120, 60, 60, 120}, 0},
		{"15 minutes below is one", []int{120, 60, 60, 60, 120}, 1},
		{"10 minutes below twice is none", []int{60, 60, 120, 60, 60, 120}, 0},
		{"a short return does not split an episode", []int{60, 60, 60, 120, 120, 60, 60, 60}, 1},
		{"15 minutes back in range ends it", []int{60, 60, 60, 120, 120, 120, 60, 60, 60}, 2},
		{"never below", []int{120, 130, 140}, 0},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			if got := episodes(every5(tt.values...), func(v int) bool { return v < 70 }); got != tt.want {
				t.Fatalf("episodes = %d, want %d", got, tt.want)
			}
		})
	}
}

func TestEpisodeEndsWhenDataStops(t *testing.T) {
	// 10 minutes below, an hour without data, 10 minutes below again: two
	// short runs, not one long episode.
	points := append(every5(60, 60), Point{At: t0.Add(70 * time.Minute), Value: 60}, Point{At: t0.Add(75 * time.Minute), Value: 60})
	if got := episodes(points, func(v int) bool { return v < 70 }); got != 0 {
		t.Fatalf("episodes = %d, want 0", got)
	}
	// 15 minutes below, 20 minutes without data, 15 minutes below: the gap
	// ends the first episode, so there are two.
	points = append(every5(60, 60, 60), Point{At: t0.Add(35 * time.Minute), Value: 60},
		Point{At: t0.Add(40 * time.Minute), Value: 60}, Point{At: t0.Add(45 * time.Minute), Value: 60})
	if got := episodes(points, func(v int) bool { return v < 70 }); got != 2 {
		t.Fatalf("episodes = %d, want 2", got)
	}
}

func TestCoverageCountsFiveMinuteSlots(t *testing.T) {
	// 1 day = 288 slots; readings in the first 72 slots = 25 %
	s := ComputeStats(every5(repeat(120, 72)...), t0, t0.Add(24*time.Hour), DefaultThresholds, 0)
	if s.CoveragePercent != 25 || !s.LowCoverage {
		t.Fatalf("coverage = %v, low = %v", s.CoveragePercent, s.LowCoverage)
	}
}

func TestPostprandial(t *testing.T) {
	eaten := t0.Add(30 * time.Minute)
	at := func(minutes, v int) Point { return Point{At: t0.Add(time.Duration(minutes) * time.Minute), Value: v} }
	points := []Point{at(20, 110), at(28, 115), at(40, 140), at(55, 180), at(70, 190), at(85, 170), at(100, 150), at(115, 130)}
	if d, ok := Postprandial(points, eaten); !ok || d != 75 {
		t.Fatalf("delta = %d (%v), want +75", d, ok)
	}
	// a meal followed by a drop
	down := []Point{at(25, 180), at(40, 150), at(55, 120), at(70, 95), at(85, 100), at(100, 110), at(115, 120)}
	if d, ok := Postprandial(down, eaten); !ok || d != -85 {
		t.Fatalf("delta = %d (%v), want -85", d, ok)
	}
	if _, ok := Postprandial(points[:4], eaten); ok {
		t.Fatal("fewer than 6 readings after the meal must give no value")
	}
	if _, ok := Postprandial([]Point{at(0, 100), at(40, 1), at(50, 1), at(60, 1), at(70, 1), at(80, 1), at(90, 1)}, eaten); ok {
		t.Fatal("without a reading in the 15 minutes before the meal there is no baseline")
	}
}

func TestCriticalAlertForReadings(t *testing.T) {
	r := GlucoseReading{ID: 7, MeasuredAt: t0, Trend: TrendFalling}
	tests := []struct {
		value int
		want  string
	}{{55, AlertCriticalLow}, {54, AlertCriticalLow}, {56, ""}, {249, ""}, {250, AlertCriticalHigh}, {400, AlertCriticalHigh}}
	for _, tt := range tests {
		r.ValueMgDl = tt.value
		a, ok := CriticalAlertFor(r, DefaultThresholds, t0)
		if (tt.want == "") == ok || (ok && a.Type != tt.want) {
			t.Fatalf("value %d: alert %q (%v), want %q", tt.value, a.Type, ok, tt.want)
		}
		if ok && (a.Severity != SeverityCritical || !a.Escalate || *a.SourceReadingID != 7 || a.SuggestedAction == nil) {
			t.Fatalf("value %d: %+v", tt.value, a)
		}
	}
	if got := CriticalAlertMessage(52, TrendFalling, t0, t0.Add(10*time.Minute)); got != "A glicemia está em 52 mg/dL e a descer." {
		t.Fatalf("message = %q", got)
	}
	// t0 is 01:00 in Lisbon (summer time)
	if got := CriticalAlertMessage(52, TrendFalling, t0, t0.Add(11*time.Minute)); got != "Às 01:00 a glicemia esteve em 52 mg/dL." {
		t.Fatalf("a late reading is told in the past tense: %q", got)
	}
}

func TestBatchAlertRaisesOneForTheLatestReading(t *testing.T) {
	reading := func(id int64, minutes, value int) GlucoseReading {
		return GlucoseReading{ID: id, MeasuredAt: t0.Add(time.Duration(minutes) * time.Minute), ValueMgDl: value, Trend: TrendStable}
	}
	// A phone back online sends an hour of low readings at once.
	var hour []GlucoseReading
	for i := 0; i < 12; i++ {
		hour = append(hour, reading(int64(i+1), i*5, 45))
	}
	now := t0.Add(56 * time.Minute)
	latest := hour[11]
	a, ok := BatchAlert(hour, &latest, DefaultThresholds, now)
	if !ok || *a.SourceReadingID != 12 || a.Message != "A glicemia está em 45 mg/dL." {
		t.Fatalf("one alert, for the newest reading: %v %+v", ok, a)
	}
	if a, _ := BatchAlert(hour, &latest, DefaultThresholds, t0.Add(80*time.Minute)); a.Message != "Às 01:55 a glicemia esteve em 45 mg/dL." {
		t.Fatalf("a batch that arrives late is told in the past tense: %q", a.Message)
	}

	recovered := append(append([]GlucoseReading(nil), hour...), reading(13, 60, 95))
	latest = recovered[12]
	if _, ok := BatchAlert(recovered, &latest, DefaultThresholds, t0.Add(61*time.Minute)); ok {
		t.Fatal("the newest reading is back inside the limits: no alert")
	}
	newer := reading(99, 70, 140) // already stored, newer than the batch
	if _, ok := BatchAlert(hour, &newer, DefaultThresholds, t0.Add(71*time.Minute)); ok {
		t.Fatal("a newer reading is already stored: the batch is history")
	}
	if _, ok := BatchAlert(hour, nil, DefaultThresholds, t0.Add(3*time.Hour)); ok {
		t.Fatal("readings older than 2 hours raise no alert")
	}
	if _, ok := BatchAlert(nil, nil, DefaultThresholds, now); ok {
		t.Fatal("an empty batch raises nothing")
	}
}

func TestWhatOthersReadOfAnAlert(t *testing.T) {
	late := CriticalAlertMessage(44, TrendUnknown, time.Date(2027, 1, 4, 14, 5, 0, 0, time.UTC), time.Date(2027, 1, 4, 15, 0, 0, 0, time.UTC))
	if got := AlertMessageFor(AccessAlertsOnly, AlertCriticalLow, late); got != "Às 14:05 a glicemia esteve muito baixa." {
		t.Errorf("a late reading is told in the past to everyone: %s", got)
	}
	account := AccountDisconnectedAlert(uuid.New(), uuid.New(), time.Now())
	if got := AlertMessageFor(AccessPatient, account.Type, account.Message); got != account.Message {
		t.Errorf("patient: %s", got)
	}
	for _, access := range []string{AccessAlertsOnly, AccessFullAccess, AccessClinician} {
		if got := AlertMessageFor(access, account.Type, account.Message); strings.Contains(got, "sua conta") {
			t.Errorf("%s: %s", access, got)
		}
	}
	note := "Estava a 50 mg/dL"
	if a := (Alert{Type: AlertCriticalLow, ResolutionNotes: &note}).SeenWith(AccessAlertsOnly); a.ResolutionNotes != nil {
		t.Error("the notes may have the value")
	}
}

func TestAlertsOnlyCaregiversSeeNoValues(t *testing.T) {
	value := 48
	a := Alert{Type: AlertCriticalLow, Message: "A glicemia está em 48 mg/dL.", SourceValueMgDl: &value}
	if got := a.SeenWith(AccessAlertsAndValues); got.SourceValueMgDl == nil || got.Message != a.Message {
		t.Fatalf("alerts_and_values sees the value: %+v", got)
	}
	got := a.SeenWith(AccessAlertsOnly)
	if got.SourceValueMgDl != nil || got.Message != "A glicemia está muito baixa." || a.SourceValueMgDl == nil {
		t.Fatalf("alerts_only sees no value (and the original is untouched): %+v", got)
	}
	sensor := Alert{Type: AlertSensorExpiring, Message: "O sensor expira amanhã às 08:00."}
	if sensor.SeenWith(AccessAlertsOnly).Message != sensor.Message {
		t.Fatal("alerts without values keep their text")
	}
}

func TestCarbsAgree(t *testing.T) {
	tests := []struct {
		estimated, catalogue float64
		want                 bool
	}{
		{30, 43, true},   // cooked rice, a little more than the model thought
		{20, 90, false},  // an apple matched with dried apple
		{30, 14, false},  // less than half
		{0, 4, true},     // meat: a few grams either way
		{2, 8, false},    // a salad matched with something starchy
		{100, 149, true}, // within 50 %
	}
	for _, tt := range tests {
		if got := CarbsAgree(tt.estimated, tt.catalogue); got != tt.want {
			t.Fatalf("CarbsAgree(%v, %v) = %v", tt.estimated, tt.catalogue, got)
		}
	}
}

func TestReadingCheck(t *testing.T) {
	now := t0.Add(time.Hour)
	ok := ReadingInput{IdempotencyKey: "k", MeasuredAt: t0, ValueMgDl: 120, Source: SourceCGM}
	if code, msg := ok.Check(now); code != "" {
		t.Fatalf("valid reading rejected: %s %s", code, msg)
	}
	device := uuid.New()
	tests := []struct {
		name   string
		change func(*ReadingInput)
		want   string
	}{
		{"five minutes ahead is fine", func(r *ReadingInput) { r.MeasuredAt = now.Add(4 * time.Minute) }, ""},
		{"more is in the future", func(r *ReadingInput) { r.MeasuredAt = now.Add(6 * time.Minute) }, RejectFuture},
		{"below 20", func(r *ReadingInput) { r.ValueMgDl = 19 }, RejectValidation},
		{"above 550", func(r *ReadingInput) { r.ValueMgDl = 551 }, RejectValidation},
		{"before 2020", func(r *ReadingInput) { r.MeasuredAt = time.Date(2019, 12, 31, 0, 0, 0, 0, time.UTC) }, RejectValidation},
		{"no key", func(r *ReadingInput) { r.IdempotencyKey = " " }, RejectValidation},
		{"unknown source", func(r *ReadingInput) { r.Source = "dexcom" }, RejectValidation},
		{"unknown trend", func(r *ReadingInput) { r.Trend = "up" }, RejectValidation},
		{"a meter reading has no device", func(r *ReadingInput) { r.Source, r.DeviceID = SourceManual, &device }, RejectValidation},
		{"a sensor reading can have one", func(r *ReadingInput) { r.DeviceID = &device }, ""},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			r := ok
			tt.change(&r)
			if code, _ := r.Check(now); code != tt.want {
				t.Fatalf("code = %q, want %q", code, tt.want)
			}
		})
	}
}

func TestComputeStatsIsStableWithReadingsAtTheSameInstant(t *testing.T) {
	// A sensor and a meter at the same minute, sent in either order.
	a := []Point{{At: t0, Value: 60}, {At: t0, Value: 120}, {At: t0.Add(5 * time.Minute), Value: 120}}
	b := []Point{{At: t0, Value: 120}, {At: t0, Value: 60}, {At: t0.Add(5 * time.Minute), Value: 120}}
	sa := ComputeStats(a, t0, t0.Add(10*time.Minute), DefaultThresholds, 0)
	sb := ComputeStats(b, t0, t0.Add(10*time.Minute), DefaultThresholds, 0)
	if *sa.TimeBelowRange != *sb.TimeBelowRange || *sa.MeanMgDl != *sb.MeanMgDl {
		t.Fatalf("the order of the input changed the metrics: %v/%v and %v/%v", *sa.TimeBelowRange, *sa.MeanMgDl, *sb.TimeBelowRange, *sb.MeanMgDl)
	}
}
