package service

import (
	"context"
	"errors"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

// What caregivers and clinicians see of the patients they follow (DVT-87).
// Each read checks the access and records it in the audit log first
// (Store.OpenPatient); without access the answer is 404.

// FollowedPatients lists the patients the user follows as a caregiver (UC066).
func (c *Care) FollowedPatients(ctx context.Context, a domain.Account, q domain.PatientListQuery, meta domain.RequestMeta) ([]domain.FollowedPatient, error) {
	q.Normalize()
	if err := q.Validate(); err != nil {
		return nil, err
	}
	return c.store.ListFollowedPatients(ctx, a.ID, q, c.now(), meta)
}

// ClinicianPatients lists the patients of the clinician's active follow-ups (UC138).
func (c *Care) ClinicianPatients(ctx context.Context, a domain.Account, q domain.PatientListQuery, meta domain.RequestMeta) ([]domain.ClinicianPatient, error) {
	if !a.HasRole(domain.RoleHealthProfessional) {
		return nil, domain.ErrForbidden
	}
	q.Normalize()
	if err := q.Validate(); err != nil {
		return nil, err
	}
	return c.store.ListClinicianPatients(ctx, a.ID, q, c.now(), meta)
}

// CaregivingAlerts is the alert history of every patient the user follows as
// a caregiver (UC120), each alert as the level of its link allows.
func (c *Care) CaregivingAlerts(ctx context.Context, a domain.Account, f domain.AlertFilter, meta domain.RequestMeta) ([]domain.FollowedAlert, string, error) {
	items, next, err := c.store.ListCaregivingAlerts(ctx, a.ID, f, meta)
	for i := range items {
		items[i].Alert = items[i].Alert.SeenWith(items[i].PermissionLevel)
	}
	return items, next, err
}

// Dashboard is what a caregiver sees of a patient for the range (UC067):
// the alerts, then the values and the diary as the level allows.
func (c *Care) Dashboard(ctx context.Context, a domain.Account, patientID uuid.UUID, from, to *time.Time, bucket time.Duration, meta domain.RequestMeta) (domain.PatientDashboard, error) {
	start, end, err := domain.ViewRange(from, to, c.now(), domain.DashboardDefaultRange, domain.DashboardMaxRange)
	if err != nil {
		return domain.PatientDashboard{}, err
	}
	acc, err := c.store.OpenPatient(ctx, a.ID, patientID, domain.ViewDashboard, meta)
	if err != nil {
		return domain.PatientDashboard{}, err
	}
	d := domain.PatientDashboard{Access: acc, From: start, To: end}
	if d.Alerts, err = c.alertsOf(ctx, acc, domain.AlertFilter{From: &start, To: &end, Limit: domain.MaxDashboardAlerts}); err != nil {
		return d, err
	}
	if acc.ShowsValues() {
		if d.LatestGlucose, err = c.latestGlucose(ctx, acc); err != nil {
			return d, err
		}
		if d.Series, err = c.store.GlucoseSeries(ctx, patientID, start, end, bucket); err != nil {
			return d, err
		}
		hr, err := c.store.LatestHeartRate(ctx, patientID)
		switch {
		case err == nil:
			d.LatestHeartRate = &hr
		case !errors.Is(err, domain.ErrNotFound):
			return d, err
		}
		p, err := c.store.LatestPrediction(ctx, patientID, c.now().Add(-domain.PredictionFreshFor))
		switch {
		case err == nil:
			d.LatestPrediction = &p
		case !errors.Is(err, domain.ErrNotFound):
			return d, err
		}
	}
	if acc.ShowsDiary() {
		if d.Meals, d.InsulinLogs, d.Activities, err = c.diaryOf(ctx, patientID, start, end); err != nil {
			return d, err
		}
	}
	return d, nil
}

// ClinicalRecord is what the clinician sees of a patient for the range
// (UC139).
func (c *Care) ClinicalRecord(ctx context.Context, a domain.Account, patientID uuid.UUID, from, to *time.Time, bucket time.Duration, meta domain.RequestMeta) (domain.ClinicalRecord, error) {
	start, end, err := domain.ViewRange(from, to, c.now(), domain.RecordDefaultRange, domain.RecordMaxRange)
	if err != nil {
		return domain.ClinicalRecord{}, err
	}
	acc, err := c.store.OpenPatient(ctx, a.ID, patientID, domain.ViewClinicalRecord, meta)
	if err != nil {
		return domain.ClinicalRecord{}, err
	}
	r := domain.ClinicalRecord{Access: acc, From: start, To: end}
	if r.Profile, err = c.store.PatientProfile(ctx, patientID); err != nil {
		return r, err
	}
	if r.Stats, err = c.history.stats(ctx, patientID, start, end); err != nil {
		return r, err
	}
	if r.Series, err = c.store.GlucoseSeries(ctx, patientID, start, end, bucket); err != nil {
		return r, err
	}
	if r.Alerts, err = c.alertsOf(ctx, acc, domain.AlertFilter{From: &start, To: &end, Limit: domain.MaxRecordAlerts}); err != nil {
		return r, err
	}
	if r.Meals, r.InsulinLogs, r.Activities, err = c.diaryOf(ctx, patientID, start, end); err != nil {
		return r, err
	}
	reports, _, err := c.store.ListReports(ctx, patientID, 1, "")
	if err != nil {
		return r, err
	}
	if len(reports) > 0 {
		r.LatestReport = &reports[0]
	}
	r.NextConsultationAt, err = c.store.NextConsultation(ctx, *acc.AssignmentID, c.now())
	return r, err
}

// UpdateClinicalNotes replaces the patient's clinical notes (UC048 A1).
func (c *Care) UpdateClinicalNotes(ctx context.Context, a domain.Account, patientID uuid.UUID, notes *string, meta domain.RequestMeta) (*string, time.Time, error) {
	notes, err := domain.ClinicalNotes(notes)
	if err != nil {
		return nil, time.Time{}, err
	}
	return c.store.UpdateClinicalNotes(ctx, a.ID, patientID, notes, meta)
}

// PatientAlerts is a followed patient's alert history (UC067, UC139).
func (c *Care) PatientAlerts(ctx context.Context, a domain.Account, patientID uuid.UUID, f domain.AlertFilter, meta domain.RequestMeta) ([]domain.Alert, string, error) {
	// Before the read is recorded: a wrong cursor reads nothing.
	if err := c.store.CheckCursor(f.Cursor); err != nil {
		return nil, "", err
	}
	acc, err := c.store.OpenPatient(ctx, a.ID, patientID, domain.ViewAlerts, meta)
	if err != nil {
		return nil, "", err
	}
	items, next, err := c.store.ListAlerts(ctx, patientID, f)
	for i := range items {
		items[i] = items[i].SeenWith(acc.AlertAccess())
	}
	return items, next, err
}

// PatientReports lists a followed patient's reports, for the clinician and
// caregivers with full_access (UC149).
func (c *Care) PatientReports(ctx context.Context, a domain.Account, patientID uuid.UUID, limit int, cursor string, meta domain.RequestMeta) ([]domain.Report, string, error) {
	if err := c.store.CheckCursor(cursor); err != nil {
		return nil, "", err
	}
	if _, err := c.store.OpenPatient(ctx, a.ID, patientID, domain.ViewReports, meta); err != nil {
		return nil, "", err
	}
	return c.store.ListReports(ctx, patientID, limit, cursor)
}

// CreatePatientReport generates a report as the patient's clinician (UC146).
// It counts towards the patient's quota, and the Iris summary follows the
// patient's consent.
func (c *Care) CreatePatientReport(ctx context.Context, a domain.Account, patientID uuid.UUID, period string, start, end time.Time, meta domain.RequestMeta) (domain.Report, error) {
	if err := domain.ValidateReportPeriod(period, start, end, domain.LisbonDate(c.now())); err != nil {
		return domain.Report{}, err
	}
	acc, err := c.store.OpenPatient(ctx, a.ID, patientID, domain.ViewNewReport, meta)
	if err != nil {
		return domain.Report{}, err
	}
	return c.history.generate(ctx, patientID, acc.UserID, acc.AssignmentID, period, start, end, domain.GeneratedByProfessional)
}

// alertsOf reads the patient's alerts as the user may see them.
func (c *Care) alertsOf(ctx context.Context, acc domain.PatientAccess, f domain.AlertFilter) ([]domain.Alert, error) {
	items, _, err := c.store.ListAlerts(ctx, acc.PatientID, f)
	for i := range items {
		items[i] = items[i].SeenWith(acc.AlertAccess())
	}
	return items, err
}

// latestGlucose is the patient's latest reading, or nil without readings.
func (c *Care) latestGlucose(ctx context.Context, acc domain.PatientAccess) (*domain.GlucoseSnapshot, error) {
	r, err := c.store.LatestReading(ctx, acc.PatientID)
	if errors.Is(err, domain.ErrNotFound) {
		return nil, nil
	}
	if err != nil {
		return nil, err
	}
	return domain.SnapshotOf(r, acc.Thresholds), nil
}

// diaryOf reads the meals of the days of [from, to), and the insulin and the
// activities of the range.
func (c *Care) diaryOf(ctx context.Context, patientID uuid.UUID, from, to time.Time) ([]domain.Meal, []domain.InsulinLog, []domain.Activity, error) {
	first, last := domain.DaysOf(from, to)
	meals, err := c.store.ListMeals(ctx, patientID, first, last)
	if err != nil {
		return nil, nil, nil, err
	}
	insulin, _, err := c.store.ListInsulinLogs(ctx, patientID, from, to)
	if err != nil {
		return nil, nil, nil, err
	}
	activities, err := c.store.ListActivities(ctx, patientID, from, to)
	return meals, insulin, activities, err
}
