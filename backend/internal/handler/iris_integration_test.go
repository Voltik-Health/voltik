package handler_test

import (
	"strings"
	"testing"
	"time"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
)

const (
	aiConsent  = `{"consent_type":"external_ai_processing","document_version":"1.0"}`
	noIrisUUID = "00000000-0000-4000-8000-000000000000"
)

// DVT-84: the chat. Rosa's latest value is 48 mg/dL; Ana is her caregiver and
// Rita her clinician.
func TestIrisChat(t *testing.T) {
	f := newFollowedPatients(t)
	f.api.ai.text = "A semana correu bem."
	const path = "/v1/me/iris/messages"
	ask := `{"question":"A Ana e a Rita querem saber como correu a semana. rosa@example.com"}`

	// Nothing works before the consent, and nothing goes out.
	expectCode(t, f.rosa, 403, "consent_required", "POST", path, ask)
	expectCode(t, f.rosa, 403, "consent_required", "GET", "/v1/me/iris/insight", "")
	expectCode(t, f.rosa, 403, "consent_required", "PUT", path+"/"+noIrisUUID+"/rating", `{"rating":"helpful"}`)
	expectCode(t, f.ana, 404, "patient_profile_not_found", "POST", path, ask)
	if f.api.ai.calls.Load() != 0 || dbtest.Count(t, `SELECT count(*) FROM iris_chat_interactions`) != 0 {
		t.Fatal("Iris was asked without the consent")
	}

	f.rosa.must(201, "POST", "/v1/me/consents", aiConsent)
	dbtest.Exec(t, `INSERT INTO teleconsultations (assignment_id, scheduled_at) VALUES ($1, now() + interval '3 days')`, f.assignment)
	m := f.rosa.must(201, "POST", path, ask)
	if m["question"] != "A Ana e a Rita querem saber como correu a semana. rosa@example.com" || m["rating"] != nil ||
		!strings.HasPrefix(m["answer"].(string), "O seu último valor está baixo: 48 mg/dL") || !strings.HasSuffix(m["answer"].(string), "A semana correu bem.") {
		t.Fatalf("message = %v", m)
	}
	// The snapshot is kept, without anyone's name.
	if n := dbtest.Count(t, `SELECT count(*) FROM iris_chat_interactions
		 WHERE clinical_context_snapshot->>'question' = 'A [removido] e a [removido] querem saber como correu a semana. [removido]'
		   AND clinical_context_snapshot#>>'{data,latest_reading,mg_dl}' = '48'
		   AND clinical_context_snapshot#>>'{data,next_consultation}' LIKE 'daqui a % dias (%)'
		   AND llm_model_version = 'test-model' AND NOT safety_guardrail_triggered`); n != 1 {
		t.Fatal("the snapshot is not what was sent")
	}
	f.rosa.must(201, "POST", path, `{"question":"And today?","language":"en"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM iris_conversations`); n != 1 {
		t.Fatalf("%d conversations, want 1", n)
	}

	for body, code := range map[string]string{
		`{"question":"  "}`: "validation_failed", `{"question":"` + strings.Repeat("a", 501) + `"}`: "validation_failed",
		`{"question":"Olá?","language":"fr"}`: "validation_failed", `{`: "invalid_request",
	} {
		expectCode(t, f.rosa, 400, code, "POST", path, body)
	}

	// Rating: only the patient's own answers.
	rating := path + "/" + id(m) + "/rating"
	f.rosa.must(204, "PUT", rating, `{"rating":"not_helpful"}`)
	f.rosa.must(204, "PUT", rating, `{"rating":"helpful"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM iris_chat_interactions WHERE id = $1 AND user_rating = 'helpful'`, id(m)); n != 1 {
		t.Fatal("the rating was not saved")
	}
	expectCode(t, f.rosa, 400, "validation_failed", "PUT", rating, `{"rating":"great"}`)
	f.manuel.must(201, "POST", "/v1/me/consents", aiConsent)
	expectCode(t, f.manuel, 404, "not_found", "PUT", rating, `{"rating":"incorrect"}`)

	// An answer with a dose never reaches the patient.
	f.api.ai.text = "Tome 4 unidades de insulina rápida."
	if m := f.manuel.must(201, "POST", path, `{"question":"Quanta insulina tomo?"}`); strings.Contains(m["answer"].(string), "4") ||
		dbtest.Count(t, `SELECT count(*) FROM iris_chat_interactions WHERE id = $1 AND safety_guardrail_triggered`, id(m)) != 1 {
		t.Fatalf("a dose got through: %v", m)
	}
	f.api.ai.text = ""
	expectCode(t, f.manuel, 503, "service_unavailable", "POST", path, ask)
	for range 18 {
		f.manuel.call("POST", path, ask)
	}
	calls := f.api.ai.calls.Load()
	expectCode(t, f.manuel, 429, "rate_limited", "POST", path, ask)
	if f.api.ai.calls.Load() != calls {
		t.Fatal("question 21 reached the model")
	}

	// Rosa follows Manuel: Voltik knows that name too.
	accept(f.rosa, f.manuel, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)
	f.api.ai.text = "Olá."
	m = f.rosa.must(201, "POST", path, `{"question":"O Manuel está bem?"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM iris_chat_interactions
		 WHERE id = $1 AND clinical_context_snapshot->>'question' = 'O [removido] está bem?'`, id(m)); n != 1 {
		t.Fatal("the name of someone the patient follows was sent")
	}

	// Revoking the consent stops everything again.
	f.rosa.must(204, "DELETE", "/v1/me/consents/external_ai_processing", "")
	expectCode(t, f.rosa, 403, "consent_required", "POST", path, ask)
}

func TestIrisTipOncePerDay(t *testing.T) {
	f := newFollowedPatients(t)
	f.rosa.must(201, "POST", "/v1/me/consents", aiConsent)
	const path = "/v1/me/iris/insight"

	// The model does not answer: no tip, and it is not asked again for an hour.
	f.rosa.must(204, "GET", path, "")
	f.rosa.must(204, "GET", path, "")
	if n := f.api.ai.calls.Load(); n != 1 {
		t.Fatalf("%d calls, want 1", n)
	}
	f.api.ai.text = "As tardes são a sua melhor altura do dia."
	dbtest.Exec(t, `UPDATE iris_daily_insights SET requested_at = now() - interval '61 minutes'`)
	atOnce(5, func() int { status, _ := f.rosa.call("GET", path, ""); return status })
	today := domain.LisbonDate(time.Now()).Format(time.DateOnly)
	if tip := f.rosa.must(200, "GET", path+"?language=pt", ""); tip["text"] != f.api.ai.text || tip["date"] != today {
		t.Fatalf("tip = %v", tip)
	}
	if n := f.api.ai.calls.Load(); n != 2 {
		t.Fatalf("%d calls for the tip of one day, want 1 more", n)
	}
	// The next day brings another one, in the same row.
	dbtest.Exec(t, `UPDATE iris_daily_insights SET insight_date = insight_date - 1`)
	f.rosa.must(200, "GET", path, "")
	if n := f.api.ai.calls.Load(); n != 3 || dbtest.Count(t, `SELECT count(*) FROM iris_daily_insights`) != 1 {
		t.Fatalf("%d calls", n)
	}
	expectCode(t, f.rosa, 400, "validation_failed", "GET", path+"?language=fr", "")
}

func TestReportSummaryOnRequest(t *testing.T) {
	f := newFollowedPatients(t)
	yesterday := domain.LisbonDate(time.Now()).AddDate(0, 0, -1)
	dbtest.Exec(t, `
		INSERT INTO glucose_readings (patient_id, measured_at, value_mg_dl, trend, source, idempotency_key)
		SELECT $1, $2::timestamptz + make_interval(mins => 5 * g), 130, 'stable', 'cgm_sensor', 'rep-' || g
		  FROM generate_series(0, 287) AS g`, f.rosaID, domain.DayStart(yesterday))
	day := yesterday.Format(time.DateOnly)
	report := f.rosa.must(201, "POST", "/v1/me/reports", `{"period_type":"day","start_date":"`+day+`","end_date":"`+day+`"}`)
	path := "/v1/me/reports/" + id(report) + "/iris-summary"
	f.rosa.must(200, "GET", "/v1/reports/"+id(report)+"/pdf", "")

	expectCode(t, f.rosa, 403, "consent_required", "POST", path, "")
	f.rosa.must(201, "POST", "/v1/me/consents", aiConsent)
	f.manuel.must(201, "POST", "/v1/me/consents", aiConsent)
	expectCode(t, f.manuel, 404, "not_found", "POST", path, "")
	expectCode(t, f.rosa, 503, "service_unavailable", "POST", path, "") // the model said nothing
	f.api.ai.text = "Tome 4 unidades."
	expectCode(t, f.rosa, 503, "service_unavailable", "POST", path, "")

	dbtest.Exec(t, `UPDATE clinical_reports SET work_impact_analysis = 'As tardes descem mais.'`)
	f.api.ai.text = "O dia correu bem."
	if r := f.rosa.must(200, "POST", path, ""); r["iris_summary"] != "O dia correu bem." ||
		r["work_impact_analysis"] != "As tardes descem mais." || r["time_in_range_percent"] != 100.0 {
		t.Fatalf("report = %v", r)
	}
	// The PDF without the summary is gone; the next export has it.
	if n := dbtest.Count(t, `SELECT count(*) FROM stored_files`); n != 0 {
		t.Fatalf("%d old PDFs left", n)
	}
	f.rosa.must(200, "GET", "/v1/reports/"+id(report)+"/pdf", "")
	calls := f.api.ai.calls.Load()
	if r := f.rosa.must(200, "POST", path, ""); r["iris_summary"] != "O dia correu bem." || f.api.ai.calls.Load() != calls ||
		dbtest.Count(t, `SELECT count(*) FROM stored_files`) != 1 {
		t.Fatal("a report with a summary comes back as it is")
	}
	dbtest.Exec(t, `UPDATE clinical_reports SET iris_summary = NULL`)
	dbtest.Exec(t, `DELETE FROM glucose_readings WHERE patient_id = $1`, f.rosaID)
	expectCode(t, f.rosa, 409, "no_readings", "POST", path, "")
}
