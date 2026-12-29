package domain

import (
	"errors"
	"slices"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"
)

func TestPatientAccessOpen(t *testing.T) {
	link, assignment := uuid.New(), uuid.New()
	caregiver := func(level string) PatientAccess { return PatientAccess{LinkID: &link, PermissionLevel: level} }
	clinician := PatientAccess{AssignmentID: &assignment}
	both := PatientAccess{LinkID: &link, PermissionLevel: AccessAlertsOnly, AssignmentID: &assignment}
	none := PatientAccess{}

	for _, c := range []struct {
		name string
		acc  PatientAccess
		view PatientView
		want []string // nil: 404
	}{
		{"alerts_only dashboard", caregiver(AccessAlertsOnly), ViewDashboard, []string{AuditRealtimeGlucoseView}},
		{"full_access dashboard", caregiver(AccessFullAccess), ViewDashboard, []string{AuditRealtimeGlucoseView, AuditFoodDiaryView}},
		{"clinician dashboard", clinician, ViewDashboard, nil},
		{"clinician record", clinician, ViewClinicalRecord, []string{AuditRealtimeGlucoseView, AuditFoodDiaryView}},
		{"caregiver record", caregiver(AccessFullAccess), ViewClinicalRecord, nil},
		{"alerts_only alerts", caregiver(AccessAlertsOnly), ViewAlerts, []string{AuditRealtimeGlucoseView}},
		{"clinician alerts", clinician, ViewAlerts, []string{AuditRealtimeGlucoseView}},
		{"alerts_and_values reports", caregiver(AccessAlertsAndValues), ViewReports, nil},
		{"full_access reports", caregiver(AccessFullAccess), ViewReports, []string{AuditReportView}},
		{"clinician PDF", clinician, ViewReportPDF, []string{AuditReportPDFExport}},
		{"alerts_only PDF", caregiver(AccessAlertsOnly), ViewReportPDF, nil},
		{"caregiver new report", caregiver(AccessFullAccess), ViewNewReport, nil},
		{"clinician new report", clinician, ViewNewReport, []string{AuditReportView}},
		{"clinician and caregiver record", both, ViewClinicalRecord, []string{AuditRealtimeGlucoseView, AuditFoodDiaryView}},
		{"stranger alerts", none, ViewAlerts, nil},
		{"full_access contacts", caregiver(AccessFullAccess), ViewEmergencyContacts, []string{AuditEmergencyContactView}},
		{"alerts_and_values contacts", caregiver(AccessAlertsAndValues), ViewEmergencyContacts, nil},
		{"clinician contacts", clinician, ViewEmergencyContacts, nil},
	} {
		got, err := c.acc.Open(c.view)
		if c.want == nil {
			if !errors.Is(err, ErrNotFound) {
				t.Errorf("%s: %v %v, want ErrNotFound", c.name, got, err)
			}
			continue
		}
		if err != nil || !slices.Equal(got, c.want) {
			t.Errorf("%s: %v %v, want %v", c.name, got, err, c.want)
		}
	}
	if both.AlertAccess() != AccessClinician || caregiver(AccessAlertsOnly).AlertAccess() != AccessAlertsOnly {
		t.Error("a clinician sees the values of the alerts, an alerts_only caregiver does not")
	}
}

func TestRangeStatus(t *testing.T) {
	limits := Thresholds{TargetMin: 70, TargetMax: 180, CriticalLow: 55, CriticalHigh: 250}
	for value, want := range map[int]string{
		40: GlucoseCriticalLow, 55: GlucoseCriticalLow, 56: GlucoseLow, 69: GlucoseLow, 70: GlucoseInRange,
		180: GlucoseInRange, 181: GlucoseHigh, 249: GlucoseHigh, 250: GlucoseCriticalHigh,
	} {
		if got := limits.RangeStatus(value); got != want {
			t.Errorf("%d mg/dL: %s, want %s", value, got, want)
		}
	}
}

func TestViewRange(t *testing.T) {
	now := time.Date(2026, 12, 17, 12, 0, 0, 0, time.UTC)
	at := func(h int) *time.Time { v := now.Add(time.Duration(h) * time.Hour); return &v }

	from, to, err := ViewRange(nil, nil, now, DashboardDefaultRange, DashboardMaxRange)
	if err != nil || !to.Equal(now) || !from.Equal(now.Add(-24*time.Hour)) {
		t.Fatalf("the default range is the last 24 hours: %v %v %v", from, to, err)
	}
	if from, to, err = ViewRange(nil, at(-48), now, DashboardDefaultRange, DashboardMaxRange); err != nil || !from.Equal(*at(-72)) || !to.Equal(*at(-48)) {
		t.Fatalf("the default range ends at to: %v %v %v", from, to, err)
	}
	var v *ValidationError
	if _, _, err = ViewRange(at(-15*24), nil, now, DashboardDefaultRange, DashboardMaxRange); !errors.As(err, &v) ||
		v.Issues[0].Issue != "the range can be at most 14 days" {
		t.Fatalf("15 days is too long for the dashboard: %v", err)
	}
	if _, _, err = ViewRange(at(0), at(-1), now, DashboardDefaultRange, DashboardMaxRange); err == nil {
		t.Fatal("to must be after from")
	}
	if _, _, err = ViewRange(at(-90*24), nil, now, RecordDefaultRange, RecordMaxRange); err != nil {
		t.Fatalf("the record takes 90 days: %v", err)
	}
}

// The day of October when the clocks go back has 25 hours, so 90 whole days
// around it are 90 times 24 hours and one more.
func TestWholeDaysAroundTheClockChange(t *testing.T) {
	day := func(year int, month time.Month, d int) time.Time {
		return time.Date(year, month, d, 0, 0, 0, 0, Lisbon)
	}
	first, after := day(2026, time.August, 3), day(2026, time.November, 1)
	if days := after.Sub(first); days != 90*24*time.Hour+time.Hour {
		t.Fatalf("this test needs 90 days with 25 hours in one of them, not %v", days)
	}
	if err := CheckRange(first, after); err != nil {
		t.Errorf("90 whole days: %v", err)
	}
	if _, _, err := ViewRange(&first, &after, after, RecordDefaultRange, RecordMaxRange); err != nil {
		t.Errorf("90 whole days of the record: %v", err)
	}
	fortnight := day(2026, time.October, 18)
	if _, _, err := ViewRange(&fortnight, &after, after, DashboardDefaultRange, DashboardMaxRange); err != nil {
		t.Errorf("14 whole days of the dashboard: %v", err)
	}

	longer := day(2026, time.August, 2)
	if CheckRange(longer, after) == nil {
		t.Error("91 days are too long")
	}
	if _, _, err := ViewRange(&longer, &after, after, RecordDefaultRange, RecordMaxRange); err == nil {
		t.Error("91 days of the record are too long")
	}
	// In March a day has 23 hours: 90 times 24 hours is still accepted, as before.
	spring := day(2026, time.April, 1)
	if err := CheckRange(spring.Add(-90*24*time.Hour), spring); err != nil {
		t.Errorf("90 times 24 hours: %v", err)
	}
}

func TestDaysAndAge(t *testing.T) {
	// 23:30 UTC on 31 March is already 1 April in Lisbon (summer time).
	first, last := DaysOf(time.Date(2026, 3, 31, 23, 30, 0, 0, time.UTC), time.Date(2026, 4, 2, 23, 0, 0, 0, time.UTC))
	if first.Format(time.DateOnly) != "2026-04-01" || last.Format(time.DateOnly) != "2026-04-02" {
		t.Fatalf("days = %s .. %s", first, last)
	}
	birth := time.Date(1968, 3, 2, 0, 0, 0, 0, time.UTC)
	if AgeOn(birth, time.Date(2026, 3, 1, 0, 0, 0, 0, time.UTC)) != 57 || AgeOn(birth, time.Date(2026, 3, 2, 0, 0, 0, 0, time.UTC)) != 58 {
		t.Fatal("the age goes up on the birthday")
	}
}

func TestPatientListQuery(t *testing.T) {
	blank := "   "
	q := PatientListQuery{Name: &blank}
	q.Normalize()
	if q.Name != nil || q.Filter != ListAll || q.Validate() != nil {
		t.Fatalf("a blank search is no search: %+v", q)
	}
	long := strings.Repeat("a", 101)
	if err := (PatientListQuery{Filter: ListAll, Name: &long}).Validate(); err == nil {
		t.Fatal("the search has at most 100 characters")
	}
	if err := (PatientListQuery{Filter: "everyone"}).Validate(); err == nil {
		t.Fatal("unknown filter")
	}
}

func TestClinicalNotes(t *testing.T) {
	notes := "  Rever a medicação.\nMarcar análises.  "
	got, err := ClinicalNotes(&notes)
	if err != nil || *got != "Rever a medicação.\nMarcar análises." {
		t.Fatalf("notes are trimmed and keep their lines: %q %v", *got, err)
	}
	blank := " \n "
	if got, err := ClinicalNotes(&blank); got != nil || err != nil {
		t.Fatal("blank notes clear them")
	}
	long := strings.Repeat("x", 5001)
	if _, err := ClinicalNotes(&long); err == nil {
		t.Fatal("at most 5000 characters")
	}
}

func TestRangeSharesAddUpTo100(t *testing.T) {
	tir, tbr, tar := RangeShares(3, 1, 1)
	if tbr != 33.3 || tar != 33.3 || tir != 33.4 {
		t.Fatalf("shares = %v %v %v", tir, tbr, tar)
	}
}
