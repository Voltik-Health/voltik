package handler

import (
	"context"
	"time"

	"github.com/oapi-codegen/nullable"

	"github.com/voltik/voltik/backend/internal/api"
	"github.com/voltik/voltik/backend/internal/domain"
)

// What caregivers and clinicians see of the patients they follow (DVT-87).

func toGlucoseSnapshot(g *domain.GlucoseSnapshot) nullable.Nullable[api.GlucoseSnapshot] {
	if g == nil {
		return nullable.NewNullNullable[api.GlucoseSnapshot]()
	}
	return nullable.NewNullableWithValue(api.GlucoseSnapshot{
		ValueMgDl: g.ValueMgDl, Trend: api.GlucoseTrend(g.Trend), MeasuredAt: g.MeasuredAt.UTC(),
		RangeStatus: api.GlucoseRangeStatus(g.RangeStatus),
	})
}

func toSeriesPoints(points []domain.SeriesPoint) []api.GlucoseSeriesPoint {
	out := make([]api.GlucoseSeriesPoint, 0, len(points))
	for _, p := range points {
		out = append(out, api.GlucoseSeriesPoint{BucketStart: p.BucketStart.UTC(), MeanMgDl: p.Mean, MinMgDl: p.Min, MaxMgDl: p.Max, ReadingsCount: p.Count})
	}
	return out
}

func toAlerts(alerts []domain.Alert) []api.Alert {
	out := make([]api.Alert, 0, len(alerts))
	for _, a := range alerts {
		out = append(out, toAlert(a))
	}
	return out
}

func (s *Server) toMeals(meals []domain.Meal) []api.Meal {
	out := make([]api.Meal, 0, len(meals))
	for _, m := range meals {
		out = append(out, toMeal(m, s.files))
	}
	return out
}

func toInsulinLogs(logs []domain.InsulinLog) []api.InsulinLog {
	out := make([]api.InsulinLog, 0, len(logs))
	for _, l := range logs {
		out = append(out, toInsulin(l))
	}
	return out
}

func toActivities(activities []domain.Activity) []api.Activity {
	out := make([]api.Activity, 0, len(activities))
	for _, a := range activities {
		out = append(out, toActivity(a))
	}
	return out
}

// resolutionOr reads the length of the chart's buckets.
func resolutionOr(r *api.GlucoseResolution, def api.GlucoseResolution) (api.GlucoseResolution, time.Duration, error) {
	res := def
	if r != nil {
		if !r.Valid() {
			return "", 0, domain.Invalid("resolution", "must be 15m or 1h")
		}
		res = *r
	}
	if res == api.N1h {
		return res, time.Hour, nil
	}
	return res, 15 * time.Minute, nil
}

// listQuery reads the filter and the name search of a list of patients.
func listQuery(filter *api.PatientListFilter, name *string) (domain.PatientListQuery, error) {
	var v domain.ValidationError
	checkEnum(&v, "filter", filter)
	q := domain.PatientListQuery{Name: name}
	if filter != nil {
		q.Filter = string(*filter)
	}
	return q, v.OrNil()
}

// alertFilterOf reads the query of an alert history.
func alertFilterOf(ack *api.AlertAckStatus, from, to *time.Time, alertType *api.AlertType, severity *api.AlertSeverity,
	limit *api.ListLimit, cursor *api.Cursor) (domain.AlertFilter, error) {
	n, err := limitOr(limit, defaultListLimit, maxListLimit)
	if err != nil {
		return domain.AlertFilter{}, err
	}
	var v domain.ValidationError
	checkEnum(&v, "ack_status", ack)
	checkEnum(&v, "alert_type", alertType)
	checkEnum(&v, "severity", severity)
	return domain.AlertFilter{
		AckStatus: stringPtr(ack), Type: stringPtr(alertType), Severity: stringPtr(severity),
		From: utc(from), To: utc(to), Limit: n, Cursor: cursorOf(cursor),
	}, v.OrNil()
}

func (s *Server) ListFollowedPatients(ctx context.Context, req api.ListFollowedPatientsRequestObject) (api.ListFollowedPatientsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	q, err := listQuery(req.Params.Filter, req.Params.Q)
	if err != nil {
		return nil, err
	}
	patients, err := s.care.FollowedPatients(ctx, a, q, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	out := api.FollowedPatientList{Items: make([]api.FollowedPatient, 0, len(patients))}
	for _, p := range patients {
		item := api.FollowedPatient{
			LinkId: p.LinkID, PatientId: p.PatientID, FullName: p.FullName,
			PermissionLevel: api.CarePermission(p.PermissionLevel), LinkedAt: p.LinkedAt.UTC(),
			LatestGlucose:    toGlucoseSnapshot(p.LatestGlucose),
			RecentSeries:     nullable.NewNullNullable[[]api.GlucoseSeriesPoint](),
			ConnectedAccount: nullableOf(p.ConnectedAccount),
			PendingAlerts:    p.PendingAlerts, PendingCriticalAlerts: p.PendingCriticalAlerts,
		}
		if domain.ShowsValues(p.PermissionLevel) {
			item.RecentSeries = nullable.NewNullableWithValue(toSeriesPoints(p.RecentSeries))
		}
		out.Items = append(out.Items, item)
	}
	return api.ListFollowedPatients200JSONResponse(out), nil
}

func (s *Server) ListCaregivingAlerts(ctx context.Context, req api.ListCaregivingAlertsRequestObject) (api.ListCaregivingAlertsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	p := req.Params
	f, err := alertFilterOf(p.AckStatus, p.From, p.To, p.AlertType, p.Severity, p.Limit, p.Cursor)
	if err != nil {
		return nil, err
	}
	alerts, next, err := s.care.CaregivingAlerts(ctx, a, f, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	out := api.CaregivingAlertPage{Items: make([]api.CaregivingAlert, 0, len(alerts)), NextCursor: nextCursor(next)}
	for _, al := range alerts {
		out.Items = append(out.Items, api.CaregivingAlert{
			PatientId: al.Alert.PatientID, PatientFullName: al.PatientName, Alert: toAlert(al.Alert),
		})
	}
	return api.ListCaregivingAlerts200JSONResponse(out), nil
}

func (s *Server) ListClinicianPatients(ctx context.Context, req api.ListClinicianPatientsRequestObject) (api.ListClinicianPatientsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	q, err := listQuery(req.Params.Filter, req.Params.Q)
	if err != nil {
		return nil, err
	}
	patients, err := s.care.ClinicianPatients(ctx, a, q, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	today := domain.LisbonDate(time.Now())
	out := api.ClinicianPatientList{Items: make([]api.ClinicianPatient, 0, len(patients))}
	for _, p := range patients {
		out.Items = append(out.Items, api.ClinicianPatient{
			AssignmentId: p.AssignmentID, PatientId: p.PatientID, FullName: p.FullName,
			Age: domain.AgeOn(p.BirthDate, today), DiabetesType: api.DiabetesType(p.DiabetesType), StartDate: dateOf(p.StartDate),
			LatestGlucose:         toGlucoseSnapshot(p.LatestGlucose),
			TimeInRangePercent:    nullableOf(p.TimeInRange),
			TimeBelowRangePercent: nullableOf(p.TimeBelowRange),
			CriticalAlerts7d:      p.CriticalAlerts7d, PendingAlerts: p.PendingAlerts,
			NextConsultationAt: nullableOf(utc(p.NextConsultationAt)),
		})
	}
	return api.ListClinicianPatients200JSONResponse(out), nil
}

func (s *Server) GetPatientDashboard(ctx context.Context, req api.GetPatientDashboardRequestObject) (api.GetPatientDashboardResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	res, bucket, err := resolutionOr(req.Params.Resolution, api.N15m)
	if err != nil {
		return nil, err
	}
	d, err := s.care.Dashboard(ctx, a, req.PatientId, utc(req.Params.From), utc(req.Params.To), bucket, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	acc := d.Access
	out := api.PatientDashboard{
		PatientId: acc.PatientID, FullName: acc.FullName, PermissionLevel: api.CarePermission(acc.PermissionLevel),
		From: d.From.UTC(), To: d.To.UTC(),
		Limits:           nullable.NewNullNullable[api.GlucoseLimits](),
		Alerts:           toAlerts(d.Alerts),
		LatestGlucose:    toGlucoseSnapshot(d.LatestGlucose),
		GlucoseSeries:    nullable.NewNullNullable[api.GlucoseSeries](),
		LatestHeartRate:  nullable.NewNullNullable[api.HeartRateSample](),
		LatestPrediction: nullable.NewNullNullable[api.GlucosePrediction](),
		Meals:            nullable.NewNullNullable[[]api.Meal](),
		InsulinLogs:      nullable.NewNullNullable[[]api.InsulinLog](),
		Activities:       nullable.NewNullNullable[[]api.Activity](),
	}
	if acc.ShowsValues() {
		out.Limits = nullable.NewNullableWithValue(api.GlucoseLimits{
			TargetMinMgDl: acc.TargetMin, TargetMaxMgDl: acc.TargetMax, CriticalLowMgDl: acc.CriticalLow, CriticalHighMgDl: acc.CriticalHigh,
		})
		out.GlucoseSeries = nullable.NewNullableWithValue(api.GlucoseSeries{Resolution: res, Items: toSeriesPoints(d.Series)})
		if d.LatestHeartRate != nil {
			out.LatestHeartRate = nullable.NewNullableWithValue(toHeartRate(*d.LatestHeartRate))
		}
		if d.LatestPrediction != nil {
			out.LatestPrediction = nullable.NewNullableWithValue(toGlucosePrediction(*d.LatestPrediction))
		}
	}
	if acc.ShowsDiary() {
		out.Meals = nullable.NewNullableWithValue(s.toMeals(d.Meals))
		out.InsulinLogs = nullable.NewNullableWithValue(toInsulinLogs(d.InsulinLogs))
		out.Activities = nullable.NewNullableWithValue(toActivities(d.Activities))
	}
	return api.GetPatientDashboard200JSONResponse(out), nil
}

func (s *Server) GetClinicalRecord(ctx context.Context, req api.GetClinicalRecordRequestObject) (api.GetClinicalRecordResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	res, bucket, err := resolutionOr(req.Params.Resolution, api.N1h)
	if err != nil {
		return nil, err
	}
	r, err := s.care.ClinicalRecord(ctx, a, req.PatientId, utc(req.Params.From), utc(req.Params.To), bucket, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	out := api.ClinicalRecord{
		PatientId: r.Access.PatientID, FullName: r.Access.FullName,
		Age:          domain.AgeOn(r.Profile.BirthDate, domain.LisbonDate(time.Now())),
		AssignmentId: *r.Access.AssignmentID, AssignmentStartDate: dateOf(r.Access.AssignmentStartDate),
		Profile: toPatient(r.Profile), From: r.From.UTC(), To: r.To.UTC(), Stats: toStats(r.Stats),
		GlucoseSeries: api.GlucoseSeries{Resolution: res, Items: toSeriesPoints(r.Series)},
		Alerts:        toAlerts(r.Alerts), Meals: s.toMeals(r.Meals), InsulinLogs: toInsulinLogs(r.InsulinLogs),
		Activities:         toActivities(r.Activities),
		LatestReport:       nullable.NewNullNullable[api.ClinicalReport](),
		NextConsultationAt: nullableOf(utc(r.NextConsultationAt)),
	}
	if r.LatestReport != nil {
		out.LatestReport = nullable.NewNullableWithValue(toReport(*r.LatestReport))
	}
	return api.GetClinicalRecord200JSONResponse(out), nil
}

func (s *Server) UpdateClinicalNotes(ctx context.Context, req api.UpdateClinicalNotesRequestObject) (api.UpdateClinicalNotesResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	b := req.Body
	if b == nil {
		return nil, noBody()
	}
	if !b.ClinicalNotes.IsSpecified() {
		return nil, domain.Invalid("clinical_notes", "is required")
	}
	notes, updated, err := s.care.UpdateClinicalNotes(ctx, a, req.PatientId, valueOf(b.ClinicalNotes), requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	return api.UpdateClinicalNotes200JSONResponse(api.ClinicalNotes{ClinicalNotes: nullableOf(notes), UpdatedAt: updated.UTC()}), nil
}

func (s *Server) ListPatientAlerts(ctx context.Context, req api.ListPatientAlertsRequestObject) (api.ListPatientAlertsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	p := req.Params
	f, err := alertFilterOf(p.AckStatus, p.From, p.To, p.AlertType, p.Severity, p.Limit, p.Cursor)
	if err != nil {
		return nil, err
	}
	items, next, err := s.care.PatientAlerts(ctx, a, req.PatientId, f, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	return api.ListPatientAlerts200JSONResponse(api.AlertPage{Items: toAlerts(items), NextCursor: nextCursor(next)}), nil
}

func (s *Server) ListPatientReports(ctx context.Context, req api.ListPatientReportsRequestObject) (api.ListPatientReportsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	limit, err := limitOr(req.Params.Limit, defaultListLimit, maxListLimit)
	if err != nil {
		return nil, err
	}
	reports, next, err := s.care.PatientReports(ctx, a, req.PatientId, limit, cursorOf(req.Params.Cursor), requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	out := api.ReportPage{Items: make([]api.ClinicalReport, 0, len(reports)), NextCursor: nextCursor(next)}
	for _, r := range reports {
		out.Items = append(out.Items, toReport(r))
	}
	return api.ListPatientReports200JSONResponse(out), nil
}

func (s *Server) CreatePatientReport(ctx context.Context, req api.CreatePatientReportRequestObject) (api.CreatePatientReportResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	b := req.Body
	if b == nil {
		return nil, noBody()
	}
	r, err := s.care.CreatePatientReport(ctx, a, req.PatientId, string(b.PeriodType), b.StartDate.Time, b.EndDate.Time, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	return api.CreatePatientReport201JSONResponse(toReport(r)), nil
}
