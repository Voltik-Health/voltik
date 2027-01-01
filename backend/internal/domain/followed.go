package domain

import (
	"fmt"
	"time"

	"github.com/google/uuid"
)

// What caregivers and clinicians see of the patients they follow (DVT-87).

const (
	// The caregiver's dashboard: the last 24 hours, at most 14 days.
	DashboardDefaultRange = 24 * time.Hour
	DashboardMaxRange     = 14 * 24 * time.Hour
	MaxDashboardAlerts    = 100

	// The clinician's record: the last 14 days, at most 90.
	RecordDefaultRange = 14 * 24 * time.Hour
	RecordMaxRange     = MaxRangeDays * 24 * time.Hour
	MaxRecordAlerts    = 200

	// The small chart in the caregiver's list.
	RecentSeriesRange  = 3 * time.Hour
	RecentSeriesBucket = 15 * time.Minute

	// The clinician's list: time in range over 14 days, critical alerts over 7.
	ClinicianStatsRange  = 14 * 24 * time.Hour
	ClinicianAlertsRange = 7 * 24 * time.Hour

	maxNameSearchLength    = 100
	maxClinicalNotesLength = 5000
)

// Filters of the patient lists.
const (
	ListAll        = "all"
	ListWithAlerts = "with_alerts"
	ListOutOfRange = "out_of_range"
)

// PatientListQuery narrows a list of followed patients.
type PatientListQuery struct {
	Filter string  // ListAll, ListWithAlerts or ListOutOfRange
	Name   *string // part of the name, without regard to case or accents
}

// Normalize trims the name and turns a blank one into no search.
func (q *PatientListQuery) Normalize() {
	q.Name = trimmedOrNil(q.Name)
	if q.Filter == "" {
		q.Filter = ListAll
	}
}

// Validate checks the query.
func (q PatientListQuery) Validate() error {
	var v ValidationError
	switch q.Filter {
	case ListAll, ListWithAlerts, ListOutOfRange:
	default:
		v.Add("filter", "must be one of the listed values")
	}
	if q.Name != nil {
		checkText(&v, "q", *q.Name, maxNameSearchLength)
	}
	return v.OrNil()
}

// FollowedAlert is an alert in the list of every patient a caregiver follows.
type FollowedAlert struct {
	PatientName     string
	PermissionLevel string // of the caregiver's link to the patient
	Alert           Alert
}

// Glucose compared with the patient's own limits.
const (
	GlucoseCriticalLow  = "critical_low"
	GlucoseLow          = "low"
	GlucoseInRange      = "in_range"
	GlucoseHigh         = "high"
	GlucoseCriticalHigh = "critical_high"
)

// RangeStatus compares a value with the limits. At or beyond a critical limit
// is critical, as for the alerts (CriticalAlertFor).
func (t Thresholds) RangeStatus(value int) string {
	switch {
	case value <= t.CriticalLow:
		return GlucoseCriticalLow
	case value >= t.CriticalHigh:
		return GlucoseCriticalHigh
	case value < t.TargetMin:
		return GlucoseLow
	case value > t.TargetMax:
		return GlucoseHigh
	}
	return GlucoseInRange
}

// GlucoseSnapshot is a patient's latest reading, however old, compared with
// their limits.
type GlucoseSnapshot struct {
	ValueMgDl   int
	Trend       string
	MeasuredAt  time.Time
	RangeStatus string
}

// SnapshotOf compares the reading with the limits.
func SnapshotOf(r GlucoseReading, t Thresholds) *GlucoseSnapshot {
	return &GlucoseSnapshot{ValueMgDl: r.ValueMgDl, Trend: r.Trend, MeasuredAt: r.MeasuredAt, RangeStatus: t.RangeStatus(r.ValueMgDl)}
}

// ShowsValues says whether a caregiver with this level sees glucose values.
func ShowsValues(level string) bool {
	return level == AccessAlertsAndValues || level == AccessFullAccess
}

// FollowedPatient is a patient in the caregiver's list (UC066).
type FollowedPatient struct {
	LinkID                uuid.UUID
	PatientID             uuid.UUID
	FullName              string
	PermissionLevel       string
	LinkedAt              time.Time
	LatestGlucose         *GlucoseSnapshot // nil with alerts_only, or without readings
	RecentSeries          []SeriesPoint    // only when ShowsValues(PermissionLevel)
	ConnectedAccount      *string          // ProviderDexcom when it feeds the sensor in use
	PendingAlerts         int
	PendingCriticalAlerts int
}

// ClinicianPatient is a patient in the clinician's list (UC138).
type ClinicianPatient struct {
	AssignmentID       uuid.UUID
	PatientID          uuid.UUID
	FullName           string
	BirthDate          time.Time
	DiabetesType       string
	StartDate          time.Time
	LatestGlucose      *GlucoseSnapshot
	TimeInRange        *float64 // nil without readings in the last 14 days
	TimeBelowRange     *float64
	CriticalAlerts7d   int
	PendingAlerts      int
	NextConsultationAt *time.Time
}

// PatientView is a read of the data of a patient who is not the caller.
type PatientView int

const (
	ViewDashboard         PatientView = iota // the caregiver's dashboard
	ViewClinicalRecord                       // the clinician's record
	ViewAlerts                               // the alert history
	ViewReports                              // the list of reports
	ViewReportPDF                            // the PDF of a report
	ViewNewReport                            // a report the clinician generates
	ViewEmergencyContacts                    // the emergency contacts
)

// PatientAccess is how a user reaches a patient who is not themselves: an
// active caregiver link, an active follow-up, or both.
type PatientAccess struct {
	PatientCard
	LinkID              *uuid.UUID
	PermissionLevel     string // of the link; empty without one
	AssignmentID        *uuid.UUID
	AssignmentStartDate time.Time
}

// Open checks that the access allows the view, and returns what the audit
// log records for it. Anyone else gets ErrNotFound, so they do not learn
// that the patient exists.
func (p PatientAccess) Open(view PatientView) ([]string, error) {
	caregiver, clinician := p.LinkID != nil, p.AssignmentID != nil
	fullAccess := caregiver && p.PermissionLevel == AccessFullAccess
	switch {
	case view == ViewDashboard && fullAccess:
		return []string{AuditRealtimeGlucoseView, AuditFoodDiaryView}, nil
	case view == ViewDashboard && caregiver:
		return []string{AuditRealtimeGlucoseView}, nil
	case view == ViewClinicalRecord && clinician:
		return []string{AuditRealtimeGlucoseView, AuditFoodDiaryView}, nil
	case view == ViewAlerts && (clinician || caregiver):
		return []string{AuditRealtimeGlucoseView}, nil
	case view == ViewReports && (clinician || fullAccess):
		return []string{AuditReportView}, nil
	case view == ViewReportPDF && (clinician || fullAccess):
		return []string{AuditReportPDFExport}, nil
	case view == ViewNewReport && clinician:
		return []string{AuditReportView}, nil
	case view == ViewEmergencyContacts && fullAccess:
		return []string{AuditEmergencyContactView}, nil
	}
	return nil, ErrNotFound
}

// ShowsValues says whether the caregiver's dashboard has glucose values.
func (p PatientAccess) ShowsValues() bool { return ShowsValues(p.PermissionLevel) }

// ShowsDiary says whether the caregiver's dashboard has meals, insulin and activities.
func (p PatientAccess) ShowsDiary() bool { return p.PermissionLevel == AccessFullAccess }

// AlertAccess is what the user sees of the patient's alerts: a clinician
// everything, a caregiver what the link allows.
func (p PatientAccess) AlertAccess() string {
	if p.AssignmentID != nil {
		return AccessClinician
	}
	return p.PermissionLevel
}

// PatientDashboard is what a caregiver sees of a patient (UC067). What the
// level does not allow is left empty.
type PatientDashboard struct {
	Access          PatientAccess
	From, To        time.Time
	Alerts          []Alert
	LatestGlucose   *GlucoseSnapshot
	Series          []SeriesPoint
	LatestHeartRate *HeartRateSample
	// LatestPrediction is the current forecast, or nil without a fresh one.
	LatestPrediction *GlucosePrediction
	Meals            []Meal
	InsulinLogs      []InsulinLog
	Activities       []Activity
}

// ClinicalRecord is what the clinician sees of a patient (UC139).
type ClinicalRecord struct {
	Access             PatientAccess
	Profile            Patient
	From, To           time.Time
	Stats              Stats
	Series             []SeriesPoint
	Alerts             []Alert
	Meals              []Meal
	InsulinLogs        []InsulinLog
	Activities         []Activity
	LatestReport       *Report
	NextConsultationAt *time.Time
}

// ViewRange is the range of a patient view: to defaults to now, and from to
// span before to. The range may be at most max long.
func ViewRange(from, to *time.Time, now time.Time, span, max time.Duration) (time.Time, time.Time, error) {
	end := now
	if to != nil {
		end = *to
	}
	start := end.Add(-span)
	if from != nil {
		start = *from
	}
	switch {
	case !end.After(start):
		return start, end, Invalid("to", "must be after from")
	case end.Sub(start) > max+clockChange:
		return start, end, Invalid("to", fmt.Sprintf("the range can be at most %d days", int(max/(24*time.Hour))))
	}
	return start, end, nil
}

// DaysOf returns the first and the last calendar day, in Portugal, of [from, to).
func DaysOf(from, to time.Time) (time.Time, time.Time) {
	return LisbonDate(from), LisbonDate(to.Add(-time.Nanosecond))
}

// AgeOn is the age in whole years on the day.
func AgeOn(birth, day time.Time) int {
	age := day.Year() - birth.Year()
	if day.Month() < birth.Month() || (day.Month() == birth.Month() && day.Day() < birth.Day()) {
		age--
	}
	return age
}

// ClinicalNotes trims the clinician's notes and checks their length. Blank
// notes clear them.
func ClinicalNotes(notes *string) (*string, error) {
	n := trimmedOrNil(notes)
	if n == nil {
		return nil, nil
	}
	var v ValidationError
	checkText(&v, "clinical_notes", *n, maxClinicalNotesLength)
	return n, v.OrNil()
}
