package handler_test

import (
	"math"
	"slices"
	"testing"
	"time"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
)

// What caregivers and clinicians see of the patients they follow (DVT-87).

// followedPatients sets up two patients and their care team:
//   - Manuel Sousa, followed by ana with alerts_only, had a critical high
//     glucose that he already acknowledged;
//   - Rosa Gonçalves, followed by ana with full_access and by rita, the
//     clinician, has a critical low glucose that no one acknowledged.
type followedPatients struct {
	api                     testAPI
	manuel, rosa, ana, rita *client
	manuelID, rosaID        string // patient ids
	anaID, ritaID           string // user ids
	manuelLink, rosaLink    string
	assignment              string
	manuelAlert, rosaAlert  string
	readingsAt              time.Time
}

func newFollowedPatients(t *testing.T) followedPatients {
	f := followedPatients{api: newFullAPI(t)}
	f.manuel = signUpPatient(t, f.api, "manuel", "1968-03-02")
	f.rosa = signUpPatient(t, f.api, "rosa", "1955-07-19")
	f.ana, f.anaID = signIn(t, f.api, "ana")
	f.rita, f.ritaID = signIn(t, f.api, "rita")
	f.manuelID, f.rosaID = patientID(f.manuel), patientID(f.rosa)
	dbtest.Exec(t, `UPDATE users SET full_name = 'Manuel Sousa' WHERE id = (SELECT user_id FROM patients WHERE id = $1)`, f.manuelID)
	dbtest.Exec(t, `UPDATE users SET full_name = 'Rosa Gonçalves' WHERE id = (SELECT user_id FROM patients WHERE id = $1)`, f.rosaID)
	makeClinician(t, f.ritaID)

	f.manuelLink = accept(f.ana, f.manuel, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)["link_id"].(string)
	f.rosaLink = accept(f.ana, f.rosa, `{"invite_type":"caregiver","permission_level":"full_access"}`)["link_id"].(string)
	f.assignment = accept(f.rita, f.rosa, `{"invite_type":"health_professional"}`)["assignment_id"].(string)

	f.readingsAt = time.Now().UTC().Truncate(time.Second)
	manuelSensor := id(f.manuel.must(201, "POST", "/v1/me/devices", `{"device_type":"cgm_sensor","brand_model":"Libre","serial_or_mac":"S-M"}`))
	rosaSensor := id(f.rosa.must(201, "POST", "/v1/me/devices", `{"device_type":"cgm_sensor","brand_model":"Libre","serial_or_mac":"S-R"}`))
	f.manuel.must(200, "POST", "/v1/me/glucose-readings/batch",
		`{"readings":[`+readingJSON("m1", f.readingsAt.Add(-2*time.Minute), 320, manuelSensor)+`]}`)
	f.rosa.must(200, "POST", "/v1/me/glucose-readings/batch", `{"readings":[`+
		readingJSON("r1", f.readingsAt.Add(-30*time.Minute), 150, rosaSensor)+","+
		readingJSON("r2", f.readingsAt.Add(-time.Minute), 48, rosaSensor)+`]}`)
	f.manuelAlert = id(items(f.manuel.must(200, "GET", "/v1/me/alerts", ""))[0].(map[string]any))
	f.rosaAlert = id(items(f.rosa.must(200, "GET", "/v1/me/alerts", ""))[0].(map[string]any))
	f.manuel.must(200, "POST", "/v1/me/alerts/"+f.manuelAlert+"/acknowledge", "")
	return f
}

func TestCaregiverSeesWhatTheLevelAllows(t *testing.T) {
	f := newFollowedPatients(t)
	bruno, _ := signIn(t, f.api, "bruno")

	// A caregiver who joined with a code gets the push of a critical alert,
	// at every level.
	for _, alert := range []string{f.manuelAlert, f.rosaAlert} {
		if n := dbtest.Count(t, `SELECT count(*) FROM alert_recipients WHERE alert_id = $1 AND user_id = $2 AND channel = 'push'`,
			alert, f.anaID); n != 1 {
			t.Fatalf("ana gets the push of alert %s", alert)
		}
	}

	// The list: Rosa first (a pending critical alert), then Manuel.
	list := items(f.ana.must(200, "GET", "/v1/caregiving/patients", ""))
	if len(list) != 2 {
		t.Fatalf("ana follows two patients: %v", list)
	}
	rosa, manuel := list[0].(map[string]any), list[1].(map[string]any)
	if rosa["full_name"] != "Rosa Gonçalves" || rosa["link_id"] != f.rosaLink || rosa["permission_level"] != "full_access" ||
		rosa["pending_alerts"] != 1.0 || rosa["pending_critical_alerts"] != 1.0 ||
		field(rosa["latest_glucose"], "value_mg_dl") != 48.0 || field(rosa["latest_glucose"], "range_status") != "critical_low" ||
		len(rosa["recent_series"].([]any)) != 2 {
		t.Fatalf("rosa: %v", rosa)
	}
	if manuel["full_name"] != "Manuel Sousa" || manuel["permission_level"] != "alerts_only" || manuel["pending_alerts"] != 0.0 ||
		manuel["latest_glucose"] != nil || manuel["recent_series"] != nil {
		t.Fatalf("alerts_only shows no values: %v", manuel)
	}
	if audited(t, "realtime_glucose_view", f.rosaID, f.anaID) != 1 || audited(t, "realtime_glucose_view", f.manuelID, f.anaID) != 0 {
		t.Fatal("the list records the views of the patients whose values it shows")
	}
	for query, want := range map[string]int{
		"?filter=with_alerts": 1, "?filter=out_of_range": 1, "?q=GONCALVES": 1, "?q=sousa": 1, "?q=zz": 0, "?filter=all&q=%20": 2,
	} {
		if n := len(items(f.ana.must(200, "GET", "/v1/caregiving/patients"+query, ""))); n != want {
			t.Errorf("%s: %d patients, want %d", query, n, want)
		}
	}
	expectCode(t, f.ana, 400, "validation_failed", "GET", "/v1/caregiving/patients?filter=everyone", "")
	if n := len(items(bruno.must(200, "GET", "/v1/caregiving/patients", ""))); n != 0 {
		t.Fatal("bruno follows no one")
	}

	// Both patients have a forecast; Rosa's newest one is a drop.
	for _, p := range []struct {
		patient    string
		value, age int
	}{{f.manuelID, 300, 1}, {f.rosaID, 90, 10}, {f.rosaID, 44, 1}} {
		dbtest.Exec(t, `INSERT INTO glucose_predictions (patient_id, horizon_minutes, predicted_mg_dl, ci_low_mg_dl, ci_high_mg_dl,
			predicted_risk, model_version, based_on_measured_at, created_at)
			VALUES ($1, 30, $2, $2 - 4, $2 + 8, 'none', 'test', now() - make_interval(mins => $3), now() - make_interval(mins => $3))`,
			p.patient, p.value, p.age)
	}

	// The dashboard with alerts_only: the alerts, without values.
	d := f.ana.must(200, "GET", "/v1/patients/"+f.manuelID+"/dashboard", "")
	alerts := d["alerts"].([]any)
	if d["permission_level"] != "alerts_only" || len(alerts) != 1 || field(alerts[0], "message") != "A glicemia está muito alta." ||
		field(alerts[0], "source_value_mg_dl") != nil || d["limits"] != nil || d["latest_glucose"] != nil || d["glucose_series"] != nil ||
		d["latest_heart_rate"] != nil || d["latest_prediction"] != nil || d["meals"] != nil || d["insulin_logs"] != nil || d["activities"] != nil {
		t.Fatalf("alerts_only dashboard: %v", d)
	}
	if audited(t, "realtime_glucose_view", f.manuelID, f.anaID) != 1 || audited(t, "food_diary_view", f.manuelID, f.anaID) != 0 {
		t.Fatal("the dashboard is recorded, without the diary")
	}

	// The dashboard with full_access: everything.
	d = f.ana.must(200, "GET", "/v1/patients/"+f.rosaID+"/dashboard", "")
	if field(d["limits"], "target_min_mg_dl") != 70.0 || field(d["latest_glucose"], "value_mg_dl") != 48.0 ||
		field(d["glucose_series"], "resolution") != "15m" || len(field(d["glucose_series"], "items").([]any)) != 2 ||
		len(d["alerts"].([]any)) != 1 || field(d["alerts"].([]any)[0], "source_value_mg_dl") != 48.0 ||
		field(d["latest_prediction"], "predicted_mg_dl") != 44.0 ||
		d["meals"] == nil || len(d["meals"].([]any)) != 0 || d["insulin_logs"] == nil || d["activities"] == nil {
		t.Fatalf("full_access dashboard: %v", d)
	}
	if audited(t, "food_diary_view", f.rosaID, f.anaID) != 1 {
		t.Fatal("full_access records the diary view")
	}
	// A forecast is only shown while it is fresh.
	dbtest.Exec(t, `UPDATE glucose_predictions SET created_at = now() - interval '16 minutes' WHERE patient_id = $1`, f.rosaID)
	if d = f.ana.must(200, "GET", "/v1/patients/"+f.rosaID+"/dashboard", ""); d["latest_prediction"] != nil || d["latest_glucose"] == nil {
		t.Fatalf("a forecast that is too old: %v", d)
	}
	from := at(f.readingsAt.Add(-15 * 24 * time.Hour))
	expectCode(t, f.ana, 400, "validation_failed", "GET", "/v1/patients/"+f.rosaID+"/dashboard?from="+from, "")
	expectCode(t, f.ana, 400, "validation_failed", "GET", "/v1/patients/"+f.rosaID+"/dashboard?resolution=2h", "")
	if d = f.ana.must(200, "GET", "/v1/patients/"+f.rosaID+"/dashboard?resolution=1h&from="+at(f.readingsAt.Add(-time.Hour)), ""); field(d["glucose_series"], "resolution") != "1h" {
		t.Fatalf("1h buckets: %v", d)
	}

	// The alerts of a followed patient.
	page := items(f.ana.must(200, "GET", "/v1/patients/"+f.manuelID+"/alerts", ""))
	if len(page) != 1 || field(page[0], "source_value_mg_dl") != nil {
		t.Fatalf("alerts_only history: %v", page)
	}
	expectCode(t, f.ana, 400, "validation_failed", "GET", "/v1/patients/"+f.manuelID+"/alerts?severity=loud", "")

	// No access, no data: strangers, the clinician on the caregivers' dashboard, revoked caregivers.
	expectCode(t, bruno, 404, "not_found", "GET", "/v1/patients/"+f.rosaID+"/dashboard", "")
	expectCode(t, bruno, 404, "not_found", "GET", "/v1/patients/"+f.rosaID+"/alerts", "")
	expectCode(t, f.rita, 404, "not_found", "GET", "/v1/patients/"+f.rosaID+"/dashboard", "")
	expectCode(t, f.ana, 404, "not_found", "GET", "/v1/patients/"+f.manuelID+"/reports", "")
	f.manuel.must(204, "POST", "/v1/me/caregivers/"+f.manuelLink+"/revoke", "")
	expectCode(t, f.ana, 404, "not_found", "GET", "/v1/patients/"+f.manuelID+"/dashboard", "")
	if n := len(items(f.ana.must(200, "GET", "/v1/caregiving/patients", ""))); n != 1 {
		t.Fatal("a revoked link leaves the list")
	}
}

// The caregiver's list of alerts: every patient, one page at a time.
func TestCaregivingAlerts(t *testing.T) {
	f := newFollowedPatients(t)
	bruno, _ := signIn(t, f.api, "bruno")
	const path = "/v1/caregiving/alerts"
	views := func(rosa, manuel int) {
		t.Helper()
		r, m := audited(t, "realtime_glucose_view", f.rosaID, f.anaID), audited(t, "realtime_glucose_view", f.manuelID, f.anaID)
		if r != rosa || m != manuel {
			t.Fatalf("recorded %d views of rosa and %d of manuel, want %d and %d", r, m, rosa, manuel)
		}
	}

	// A wrong request reads nothing, so nothing is recorded.
	for _, query := range []string{"?cursor=zz", "?severity=loud", "?limit=0"} {
		expectCode(t, f.ana, 400, "validation_failed", "GET", path+query, "")
	}
	views(0, 0)

	// Newest first: Rosa with the value (full_access), Manuel without it
	// (alerts_only). Only the patients in the page are recorded.
	first := f.ana.must(200, "GET", path+"?limit=1", "")
	rosa := items(first)
	if len(rosa) != 1 || field(rosa[0], "patient_id") != f.rosaID || field(rosa[0], "patient_full_name") != "Rosa Gonçalves" ||
		field(field(rosa[0], "alert"), "id") != f.rosaAlert || field(field(rosa[0], "alert"), "source_value_mg_dl") != 48.0 ||
		first["next_cursor"] == nil {
		t.Fatalf("first page: %v", first)
	}
	views(1, 0)
	second := f.ana.must(200, "GET", path+"?limit=1&cursor="+first["next_cursor"].(string), "")
	manuel := items(second)
	if len(manuel) != 1 || field(manuel[0], "patient_id") != f.manuelID || field(field(manuel[0], "alert"), "id") != f.manuelAlert ||
		field(field(manuel[0], "alert"), "source_value_mg_dl") != nil ||
		field(field(manuel[0], "alert"), "message") != "A glicemia está muito alta." ||
		field(field(field(manuel[0], "alert"), "acknowledged_by"), "full_name") != "Manuel Sousa" || second["next_cursor"] != nil {
		t.Fatalf("second page: %v", second)
	}
	views(1, 1)
	if n := len(items(f.ana.must(200, "GET", path+"?limit=2", ""))); n != 2 {
		t.Fatalf("both patients in one page: %d alerts", n)
	}

	for query, want := range map[string]string{
		"?ack_status=pending":                            f.rosaID,
		"?alert_type=critical_high&severity=critical":    f.manuelID,
		"?from=" + at(f.readingsAt.Add(-90*time.Second)): f.rosaID,
		"?to=" + at(f.readingsAt.Add(-90*time.Second)):   f.manuelID,
	} {
		if list := items(f.ana.must(200, "GET", path+query, "")); len(list) != 1 || field(list[0], "patient_id") != want {
			t.Errorf("%s: %v", query, list)
		}
	}

	// Who follows no one as a caregiver has an empty list, the clinician too.
	for _, c := range []*client{bruno, f.rita, f.rosa} {
		if list := items(c.must(200, "GET", path, "")); len(list) != 0 {
			t.Fatalf("alerts of someone else: %v", list)
		}
	}

	// A revoked link and a deleted account leave the list.
	f.manuel.must(204, "POST", "/v1/me/caregivers/"+f.manuelLink+"/revoke", "")
	if list := items(f.ana.must(200, "GET", path, "")); len(list) != 1 || field(list[0], "patient_id") != f.rosaID {
		t.Fatalf("without manuel: %v", list)
	}
	f.rosa.must(204, "DELETE", "/v1/me", "")
	if list := items(f.ana.must(200, "GET", path, "")); len(list) != 0 {
		t.Fatalf("without rosa: %v", list)
	}
}

func TestClinicianSeesTheRecord(t *testing.T) {
	f := newFollowedPatients(t)

	expectCode(t, f.ana, 403, "forbidden", "GET", "/v1/professional/patients", "")
	list := items(f.rita.must(200, "GET", "/v1/professional/patients", ""))
	if len(list) != 1 {
		t.Fatalf("rita follows rosa: %v", list)
	}
	rosa := list[0].(map[string]any)
	age := float64(domain.AgeOn(time.Date(1955, 7, 19, 0, 0, 0, 0, time.UTC), domain.LisbonDate(time.Now())))
	below, _ := rosa["time_below_range_percent"].(float64)
	if rosa["assignment_id"] != f.assignment || rosa["full_name"] != "Rosa Gonçalves" || rosa["age"] != age || rosa["diabetes_type"] != "type_1" ||
		field(rosa["latest_glucose"], "range_status") != "critical_low" || below < 16 || below > 20 ||
		math.Abs(rosa["time_in_range_percent"].(float64)+below-100) > 0.01 || rosa["critical_alerts_7d"] != 1.0 || rosa["pending_alerts"] != 1.0 ||
		rosa["next_consultation_at"] != nil {
		t.Fatalf("rosa: %v", rosa)
	}
	if audited(t, "realtime_glucose_view", f.rosaID, f.ritaID) != 1 {
		t.Fatal("the list records the view")
	}
	for query, want := range map[string]int{"?filter=with_alerts": 1, "?filter=out_of_range": 1, "?q=manuel": 0} {
		if n := len(items(f.rita.must(200, "GET", "/v1/professional/patients"+query, ""))); n != want {
			t.Errorf("%s: %d patients, want %d", query, n, want)
		}
	}

	// The record.
	dbtest.Exec(t, `INSERT INTO teleconsultations (assignment_id, scheduled_at) VALUES ($1, now() + interval '3 days')`, f.assignment)
	r := f.rita.must(200, "GET", "/v1/patients/"+f.rosaID+"/clinical-record", "")
	alerts := r["alerts"].([]any)
	if r["assignment_id"] != f.assignment || r["age"] != age || field(r["profile"], "clinical_notes") != nil ||
		field(r["stats"], "readings_count") != 2.0 || field(r["glucose_series"], "resolution") != "1h" ||
		len(alerts) != 1 || field(alerts[0], "source_value_mg_dl") != 48.0 || len(r["meals"].([]any)) != 0 ||
		r["latest_report"] != nil || r["next_consultation_at"] == nil {
		t.Fatalf("record: %v", r)
	}
	if audited(t, "realtime_glucose_view", f.rosaID, f.ritaID) != 1 || audited(t, "food_diary_view", f.rosaID, f.ritaID) != 1 {
		t.Fatal("the record adds the view of the diary; the list already recorded the glucose")
	}
	expectCode(t, f.ana, 404, "not_found", "GET", "/v1/patients/"+f.rosaID+"/clinical-record", "")
	expectCode(t, f.rita, 404, "not_found", "GET", "/v1/patients/"+f.manuelID+"/clinical-record", "")
	expectCode(t, f.rita, 400, "validation_failed", "GET", "/v1/patients/"+f.rosaID+"/clinical-record?from="+at(f.readingsAt.Add(-91*24*time.Hour)), "")
	if page := items(f.rita.must(200, "GET", "/v1/patients/"+f.rosaID+"/alerts", "")); len(page) != 1 || field(page[0], "source_value_mg_dl") != 48.0 {
		t.Fatalf("the clinician sees the values of the alerts: %v", page)
	}

	// The clinical notes: the clinician writes them, the patient reads them.
	notes := f.rita.must(200, "PATCH", "/v1/patients/"+f.rosaID+"/clinical-notes", `{"clinical_notes":"  Rever a medicação.\nMarcar análises. "}`)
	if notes["clinical_notes"] != "Rever a medicação.\nMarcar análises." || notes["updated_at"] == nil {
		t.Fatalf("notes: %v", notes)
	}
	if p := f.rosa.must(200, "GET", "/v1/me/patient", ""); p["clinical_notes"] != "Rever a medicação.\nMarcar análises." {
		t.Fatalf("rosa reads the notes: %v", p)
	}
	expectCode(t, f.rita, 400, "validation_failed", "PATCH", "/v1/patients/"+f.rosaID+"/clinical-notes", `{}`)
	expectCode(t, f.ana, 404, "not_found", "PATCH", "/v1/patients/"+f.rosaID+"/clinical-notes", `{"clinical_notes":"x"}`)
	if notes = f.rita.must(200, "PATCH", "/v1/patients/"+f.rosaID+"/clinical-notes", `{"clinical_notes":null}`); notes["clinical_notes"] != nil {
		t.Fatalf("null clears the notes: %v", notes)
	}
	if audited(t, "clinical_notes_change", f.rosaID, f.ritaID) != 2 {
		t.Fatal("each change of the notes is recorded")
	}

	// When the follow-up ends, the access ends.
	f.rosa.must(204, "POST", "/v1/assignments/"+f.assignment+"/end", "")
	expectCode(t, f.rita, 404, "not_found", "GET", "/v1/patients/"+f.rosaID+"/clinical-record", "")
	expectCode(t, f.rita, 404, "not_found", "PATCH", "/v1/patients/"+f.rosaID+"/clinical-notes", `{"clinical_notes":"x"}`)
	if n := len(items(f.rita.must(200, "GET", "/v1/professional/patients", ""))); n != 0 {
		t.Fatal("an ended follow-up leaves the list")
	}
}

// Repeated reads are one audit row in 5 minutes, for the same person, patient
// and operation (SRS UC021).
func TestRepeatedReadsAreOneRow(t *testing.T) {
	f := newFollowedPatients(t)
	const view = "realtime_glucose_view"
	// The audit log cannot be changed, so the test writes the earlier read.
	readBefore := func(actor string, ago time.Duration) {
		dbtest.Exec(t, `INSERT INTO data_access_audit_log (actor_user_id, target_patient_id, operation, ip_address, created_at)
			VALUES ($1, $2, $3, '192.0.2.10', now() - make_interval(secs => $4))`, actor, f.rosaID, view, ago.Seconds())
	}
	expect := func(when string, actor, patient string, want int) {
		t.Helper()
		if n := audited(t, view, patient, actor); n != want {
			t.Fatalf("%s: %d rows, want %d", when, n, want)
		}
	}

	readBefore(f.anaID, 4*time.Minute)
	f.ana.must(200, "GET", "/v1/caregiving/patients", "")
	f.ana.must(200, "GET", "/v1/patients/"+f.rosaID+"/dashboard", "")
	f.ana.must(200, "GET", "/v1/patients/"+f.rosaID+"/alerts", "")
	expect("ana read rosa's data 4 minutes ago", f.anaID, f.rosaID, 1)
	f.ana.must(200, "GET", "/v1/patients/"+f.manuelID+"/alerts", "")
	expect("another patient", f.anaID, f.manuelID, 1)
	if n := audited(t, "food_diary_view", f.rosaID, f.anaID); n != 1 {
		t.Fatalf("another operation: %d rows, want 1", n)
	}

	readBefore(f.ritaID, 6*time.Minute)
	f.rita.must(200, "GET", "/v1/professional/patients", "")
	f.rita.must(200, "GET", "/v1/patients/"+f.rosaID+"/clinical-record", "")
	f.rita.must(200, "GET", "/v1/patients/"+f.rosaID+"/alerts", "")
	expect("rita read rosa's data 6 minutes ago", f.ritaID, f.rosaID, 2)
}

func TestReportsOfFollowedPatients(t *testing.T) {
	f := newFollowedPatients(t)
	bruno, _ := signIn(t, f.api, "bruno")
	today := domain.LisbonDate(time.Now())
	period := `{"period_type":"custom","start_date":"` + today.AddDate(0, 0, -1).Format(time.DateOnly) + `","end_date":"` + today.Format(time.DateOnly) + `"}`

	// Only the clinician generates them, as a professional of the follow-up.
	expectCode(t, f.ana, 404, "not_found", "POST", "/v1/patients/"+f.rosaID+"/reports", period)
	report := f.rita.must(201, "POST", "/v1/patients/"+f.rosaID+"/reports", period)
	if report["generated_by_role"] != "professional" {
		t.Fatalf("report: %v", report)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM clinical_reports WHERE id = $1 AND assignment_id = $2`, id(report), f.assignment); n != 1 {
		t.Fatal("the report belongs to the follow-up")
	}
	if audited(t, "report_view", f.rosaID, f.ritaID) != 1 {
		t.Fatal("a new report reads the patient's data, and is recorded")
	}
	if r := f.rita.must(200, "GET", "/v1/patients/"+f.rosaID+"/clinical-record", ""); field(r["latest_report"], "id") != id(report) {
		t.Fatalf("the record shows the latest report: %v", r["latest_report"])
	}

	// The clinician and full_access caregivers read them and export the PDF.
	for _, c := range []*client{f.rita, f.ana} {
		if list := items(c.must(200, "GET", "/v1/patients/"+f.rosaID+"/reports", "")); len(list) != 1 {
			t.Fatalf("reports: %v", list)
		}
		if link := c.must(200, "GET", "/v1/reports/"+id(report)+"/pdf", ""); link["url"] == nil {
			t.Fatalf("PDF: %v", link)
		}
	}
	f.ana.must(200, "GET", "/v1/patients/"+f.rosaID+"/reports", "")
	f.ana.must(200, "GET", "/v1/reports/"+id(report)+"/pdf", "")
	if audited(t, "report_view", f.rosaID, f.anaID) != 1 || audited(t, "report_pdf_export", f.rosaID, f.anaID) != 2 ||
		audited(t, "report_pdf_export", f.rosaID, f.ritaID) != 1 {
		t.Fatal("repeated reads are one row, and each export has its own")
	}
	rosaUser := f.rosa.must(200, "GET", "/v1/me", "")["id"].(string)
	f.rosa.must(200, "GET", "/v1/reports/"+id(report)+"/pdf", "")
	if audited(t, "report_pdf_export", f.rosaID, rosaUser) != 0 {
		t.Fatal("the patient's own export is not recorded")
	}
	expectCode(t, bruno, 404, "not_found", "GET", "/v1/reports/"+id(report)+"/pdf", "")
	expectCode(t, f.manuel, 404, "not_found", "GET", "/v1/reports/"+id(report)+"/pdf", "")
	expectCode(t, bruno, 404, "not_found", "GET", "/v1/patients/"+f.rosaID+"/reports", "")

	// The clinician's reports count towards the patient's 20 a day; the weekly
	// ones do not. Of two requests at the same time, one takes the last report.
	dbtest.Exec(t, `INSERT INTO clinical_reports (patient_id, period_type, start_date, end_date, generated_by_role,
		time_in_range_percent, time_below_range_percent, time_above_range_percent, mean_glucose_mg_dl)
		SELECT $1::uuid, 'day', $2::date, $2::date, 'patient', 75, 25, 0, 112 FROM generate_series(1, 18)
		UNION ALL
		SELECT $1::uuid, 'week', $2::date - 7 * n, $2::date - 7 * n + 6, 'system_scheduled', 75, 25, 0, 112 FROM generate_series(1, 3) AS n`,
		f.rosaID, today)
	if got := atOnce(4, func() int {
		status, _ := f.rita.call("POST", "/v1/patients/"+f.rosaID+"/reports", period)
		return status
	}); !slices.Equal(got, []int{201, 429, 429, 429}) {
		t.Fatalf("four reports at the same time, with one left: %v", got)
	}
	expectCode(t, f.rita, 429, "rate_limited", "POST", "/v1/patients/"+f.rosaID+"/reports", period)
	expectCode(t, f.rosa, 429, "rate_limited", "POST", "/v1/me/reports", period)
}

// A wrong cursor is a 400 that reads nothing, so nothing is recorded.
func TestWrongCursorIsNotARead(t *testing.T) {
	f := newFollowedPatients(t)
	for _, list := range []string{"alerts", "reports"} {
		expectCode(t, f.rita, 400, "validation_failed", "GET", "/v1/patients/"+f.rosaID+"/"+list+"?cursor=zz", "")
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM data_access_audit_log WHERE actor_user_id = $1`, f.ritaID); n != 0 {
		t.Fatalf("%d reads recorded, want 0", n)
	}
}
