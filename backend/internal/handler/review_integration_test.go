package handler_test

// Integration tests of the fixes from the review of PR #12 (DVT-79).

import (
	"bytes"
	"context"
	"crypto/sha1"
	"encoding/hex"
	"fmt"
	"io"
	"log/slog"
	"mime/multipart"
	"net/http/httptest"
	"slices"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/push"
	"github.com/voltik/voltik/backend/internal/sms"
)

func discard() *slog.Logger { return slog.New(slog.NewTextHandler(io.Discard, nil)) }

// recordingSender keeps the body of the last push sent to each token.
type recordingSender struct {
	mu     sync.Mutex
	bodies map[string]string
}

func (r *recordingSender) Send(_ context.Context, token string, data map[string]string, _ push.Delivery) (string, error) {
	r.mu.Lock()
	defer r.mu.Unlock()
	r.bodies[token] = data["body"]
	return "projects/test/messages/" + token, nil
}

// --- Alerts: one per batch, the repeat window, late readings -------------------------------

func TestBatchOfLateReadingsRaisesOneAlert(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	sensor := manuel.must(201, "POST", "/v1/me/devices", `{"device_type":"cgm_sensor","brand_model":"Libre","serial_or_mac":"S1"}`)
	now := time.Now().UTC().Truncate(time.Minute)

	// The phone was offline for an hour: 12 low readings arrive at once.
	var batch []string
	for i := 0; i < 12; i++ {
		batch = append(batch, readingJSON(fmt.Sprintf("b%d", i), now.Add(time.Duration(-80+5*i)*time.Minute), 45, id(sensor)))
	}
	manuel.must(200, "POST", "/v1/me/glucose-readings/batch", `{"readings":[`+strings.Join(batch, ",")+`]}`)
	alerts := items(manuel.must(200, "GET", "/v1/me/alerts", ""))
	if len(alerts) != 1 {
		t.Fatalf("one alert for the whole batch, got %d", len(alerts))
	}
	newest := now.Add(-25 * time.Minute).In(domain.Lisbon).Format("15:04")
	if msg := field(alerts[0], "message"); msg != "Às "+newest+" a glicemia esteve em 45 mg/dL." {
		t.Fatalf("a late reading is told in the past tense: %v", msg)
	}
	alertID := field(alerts[0], "id").(string)

	// Acknowledged: another low reading within 30 minutes changes nothing.
	manuel.must(200, "POST", "/v1/me/alerts/"+alertID+"/acknowledge", "")
	manuel.must(200, "POST", "/v1/me/glucose-readings/batch", `{"readings":[`+readingJSON("c1", now.Add(-20*time.Minute), 44, id(sensor))+`]}`)
	alerts = items(manuel.must(200, "GET", "/v1/me/alerts", ""))
	if len(alerts) != 1 || field(alerts[0], "ack_status") != "acknowledged" || field(alerts[0], "message") != "Às "+newest+" a glicemia esteve em 45 mg/dL." {
		t.Fatalf("an acknowledged alert is not repeated within 30 minutes: %v", alerts)
	}

	// Dismissed as a false alarm: the next low reading raises a new alert.
	manuel.must(200, "POST", "/v1/me/alerts/"+alertID+"/resolve", `{"status":"dismissed"}`)
	manuel.must(200, "POST", "/v1/me/glucose-readings/batch", `{"readings":[`+readingJSON("c2", now.Add(-15*time.Minute), 43, id(sensor))+`]}`)
	if n := len(items(manuel.must(200, "GET", "/v1/me/alerts", ""))); n != 2 {
		t.Fatalf("after a dismissal a new low raises a new alert: %d alerts", n)
	}

	// A batch whose newest reading is back inside the limits raises nothing.
	before := dbtest.Count(t, `SELECT count(*) FROM alerts`)
	manuel.must(200, "POST", "/v1/me/glucose-readings/batch", `{"readings":[`+
		readingJSON("d1", now.Add(-10*time.Minute), 300, id(sensor))+`,`+readingJSON("d2", now.Add(-5*time.Minute), 150, id(sensor))+`]}`)
	if dbtest.Count(t, `SELECT count(*) FROM alerts`) != before {
		t.Fatal("the patient is back in range: no alert for the high reading before")
	}
}

func TestManualReadingChangesDismissTheirAlert(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	now := time.Now().UTC().Truncate(time.Second)
	low := manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"m1","measured_at":"`+at(now.Add(-2*time.Minute))+`","value_mg_dl":45}`)
	path := fmt.Sprintf("/v1/me/glucose-readings/%.0f", low["id"].(float64))

	manuel.must(200, "PATCH", path, `{"value_mg_dl":50}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts WHERE ack_status = 'pending'`); n != 1 {
		t.Fatalf("still below the critical limit: the alert stays (%d pending)", n)
	}
	manuel.must(200, "PATCH", path, `{"value_mg_dl":145}`) // a typo: 145, not 45
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts WHERE ack_status = 'dismissed' AND next_escalation_at IS NULL
		AND resolution_notes LIKE 'A leitura foi corrigida%'`); n != 1 {
		t.Fatal("a reading corrected to a normal value dismisses its alert and stops the escalation")
	}

	other := manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"m2","measured_at":"`+at(now)+`","value_mg_dl":40}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts WHERE ack_status = 'pending'`); n != 1 {
		t.Fatal("the dismissed alert does not hold back a new one")
	}
	manuel.must(204, "DELETE", fmt.Sprintf("/v1/me/glucose-readings/%.0f", other["id"].(float64)), "")
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts WHERE ack_status = 'dismissed' AND resolution_notes = 'A leitura foi apagada.'`); n != 1 {
		t.Fatal("a deleted reading dismisses its alert")
	}
}

// Two values typed one after the other, and the first was wrong: the alert is about the one that stays.
func TestAlertFollowsTheReadingThatStays(t *testing.T) {
	api := newFullAPI(t)
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	now := time.Now().UTC().Truncate(time.Second)
	prick := func(key string, at_ time.Time, value int) string {
		r := rosa.must(201, "POST", "/v1/me/glucose-readings", fmt.Sprintf(`{"idempotency_key":%q,"measured_at":%q,"value_mg_dl":%d}`, key, at(at_), value))
		return fmt.Sprintf("/v1/me/glucose-readings/%.0f", r["id"].(float64))
	}
	pending := func(value int) {
		t.Helper()
		if n := dbtest.Count(t, `SELECT count(*) FROM alerts a JOIN glucose_readings g ON g.id = a.source_reading_id
			WHERE a.ack_status = 'pending' AND a.next_escalation_at IS NOT NULL AND g.value_mg_dl = $1`, value); n != 1 ||
			dbtest.Count(t, `SELECT count(*) FROM alerts WHERE ack_status = 'pending'`) != 1 {
			t.Fatalf("one alert about %d expected", value)
		}
	}
	wrong := prick("a", now.Add(-2*time.Minute), 52)
	prick("b", now.Add(-time.Minute), 38)
	pending(38)
	rosa.must(204, "DELETE", wrong, "")
	pending(38)
	last := prick("c", now, 35)
	pending(35)
	rosa.must(204, "DELETE", last, "")
	pending(38)
	// A normal value that was in fact very low, and a very high one that was very low.
	normal := prick("d", now, 145)
	dbtest.Exec(t, `UPDATE alerts SET ack_status = 'dismissed', next_escalation_at = NULL, acknowledged_at = now()`)
	rosa.must(200, "PATCH", normal, `{"value_mg_dl":45}`)
	pending(45)
	rosa.must(200, "PATCH", normal, `{"value_mg_dl":410}`)
	pending(410)
	rosa.must(200, "PATCH", normal, `{"value_mg_dl":41}`)
	pending(41)
}

func TestEscalationStopsForADeletedPatient(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	pid := patientID(manuel)
	dbtest.Exec(t, `INSERT INTO emergency_contacts (patient_id, full_name, phone, call_priority, notify_by_sms)
		VALUES ($1, 'Ana', '+351913000000', 1, TRUE)`, pid)
	manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"m1","measured_at":"`+at(time.Now().UTC())+`","value_mg_dl":45}`)
	dbtest.Exec(t, `UPDATE patients SET deleted_at = now() WHERE id = $1`, pid)
	for i := 0; i < 3; i++ {
		dbtest.Exec(t, `UPDATE alerts SET next_escalation_at = now() - interval '1 second' WHERE next_escalation_at IS NOT NULL`)
		api.alerts.Escalate(context.Background())
	}
	if dbtest.Count(t, `SELECT count(*) FROM sms_messages`) != 0 || dbtest.Count(t, `SELECT count(*) FROM alerts WHERE next_escalation_at IS NOT NULL`) != 0 {
		t.Fatal("no texts about a deleted patient, and the escalation stops")
	}
}

// --- Caregivers: revoked links and alerts_only ------------------------------------------------

func TestCaregiverAccessToAlerts(t *testing.T) {
	api := newFullAPI(t)
	ctx := context.Background()
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	ines, inesID := signIn(t, api, "ines")
	rui, ruiID := signIn(t, api, "rui")
	eva, evaID := signIn(t, api, "eva")
	pid := patientID(manuel)
	dbtest.Exec(t, `INSERT INTO caregiver_links (patient_id, caregiver_user_id, permission_level, status, linked_at)
		VALUES ($1, $2, 'alerts_only', 'active', now()), ($1, $3, 'alerts_and_values', 'active', now()),
		       ($1, $4, 'alerts_and_values', 'active', now())`, pid, inesID, ruiID, evaID)
	manuel.must(201, "POST", "/v1/me/push-tokens", `{"platform":"android","push_token":"fcm-manuel"}`)
	ines.must(201, "POST", "/v1/me/push-tokens", `{"platform":"android","push_token":"fcm-ines"}`)
	rui.must(201, "POST", "/v1/me/push-tokens", `{"platform":"android","push_token":"fcm-rui"}`)
	eva.must(201, "POST", "/v1/me/push-tokens", `{"platform":"android","push_token":"fcm-eva"}`)
	manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"m1","measured_at":"`+at(time.Now().UTC())+`","value_mg_dl":48}`)
	alertID := field(items(manuel.must(200, "GET", "/v1/me/alerts", ""))[0], "id").(string)

	// Before the pushes go out, Rui's link is revoked and Eva deletes the account.
	dbtest.Exec(t, `UPDATE caregiver_links SET status = 'revoked', revoked_at = now() WHERE caregiver_user_id = $1`, ruiID)
	eva.must(204, "DELETE", "/v1/me", "")
	sender := &recordingSender{bodies: map[string]string{}}
	push.NewOutbox(api.store, sender, discard()).Drain(ctx)
	if sender.bodies["fcm-manuel"] != "A glicemia está em 48 mg/dL." || sender.bodies["fcm-ines"] != "Test manuel: A glicemia está muito baixa." {
		t.Fatalf("the patient sees the value, ines (alerts_only) does not: %v", sender.bodies)
	}
	if len(sender.bodies) != 2 {
		t.Fatalf("neither rui nor eva gets a push: %v", sender.bodies)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM alert_recipients WHERE user_id IN ($1, $2) AND channel = 'push' AND delivery_status = 'failed'
		AND last_error = 'The person can no longer see the patient''s alerts.'`, ruiID, evaID); n != 2 {
		t.Fatalf("%d pushes recorded as not sent, want rui's and eva's", n)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts WHERE next_escalation_at > now() + interval '1 minute'`); n != 1 {
		t.Fatal("a caregiver who left does not make the alert escalate at once")
	}

	// The API answers ines without the value, and rui not at all.
	acked := ines.must(200, "POST", "/v1/me/alerts/"+alertID+"/acknowledge", "")
	if acked["source_value_mg_dl"] != nil || acked["message"] != "A glicemia está muito baixa." || acked["ack_status"] != "acknowledged" {
		t.Fatalf("alerts_only sees no value: %v", acked)
	}
	expectCode(t, rui, 404, "not_found", "POST", "/v1/me/alerts/"+alertID+"/resolve", `{"status":"resolved"}`)
	if mine := items(manuel.must(200, "GET", "/v1/me/alerts", ""))[0]; field(mine, "source_value_mg_dl") != 48.0 {
		t.Fatalf("the patient still sees the value: %v", mine)
	}
	users, err := api.store.AlertUsers(ctx, uuid.MustParse(alertID), uuid.Nil)
	if err != nil || len(users) != 2 || slices.Contains(users, uuid.MustParse(ruiID)) || slices.Contains(users, uuid.MustParse(evaID)) {
		t.Fatalf("alert_closed goes to manuel and ines only: %v %v", users, err)
	}

	// The audit log has what the caregiver did, once each. Asking again only
	// shows the alert, which is a read; the patient's own actions are not recorded.
	records := func(actor string, acknowledged, closed, views int) {
		t.Helper()
		if a, c, v := audited(t, "alert_acknowledged", pid, actor), audited(t, "alert_closed", pid, actor),
			audited(t, "realtime_glucose_view", pid, actor); a != acknowledged || c != closed || v != views {
			t.Fatalf("recorded %d acknowledged, %d closed and %d views, want %d, %d and %d", a, c, v, acknowledged, closed, views)
		}
	}
	records(inesID, 1, 0, 0)
	ines.must(200, "POST", "/v1/me/alerts/"+alertID+"/acknowledge", "")
	records(inesID, 1, 0, 1)
	manuel.must(200, "POST", "/v1/me/alerts/"+alertID+"/acknowledge", "")
	ines.must(200, "POST", "/v1/me/alerts/"+alertID+"/resolve", `{"status":"resolved"}`)
	records(inesID, 1, 1, 1)
	records(manuel.must(200, "GET", "/v1/me", "")["id"].(string), 0, 0, 0)
}

// --- Outboxes ----------------------------------------------------------------------------------

func TestPushOutboxFencesAndGivesUp(t *testing.T) {
	api := newFullAPI(t)
	ctx := context.Background()
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	manuel.must(201, "POST", "/v1/me/push-tokens", `{"platform":"android","push_token":"fcm-manuel"}`)
	manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"m1","measured_at":"`+at(time.Now().UTC())+`","value_mg_dl":45}`)

	// A worker claims the push and stalls past its lease; another claims it again.
	now := time.Now().Add(time.Second)
	first, err := api.store.ClaimPushJobs(ctx, now, 5)
	if err != nil || len(first) != 1 || first[0].Attempts != 1 || first[0].Access != domain.AccessPatient ||
		first[0].PatientID.String() != patientID(manuel) {
		t.Fatalf("first claim: %+v %v", first, err)
	}
	second, err := api.store.ClaimPushJobs(ctx, now.Add(3*time.Minute), 5)
	if err != nil || len(second) != 1 || second[0].Attempts != 2 {
		t.Fatalf("claim after the lease: %+v %v", second, err)
	}
	if err := api.store.PushSent(ctx, first[0].RecipientID, first[0].Attempts, "stale"); err != nil {
		t.Fatal(err)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM alert_recipients WHERE channel = 'push' AND delivery_status = 'pending'`); n != 1 {
		t.Fatal("a worker whose lease expired cannot record a result")
	}

	// A push already claimed MaxPushAttempts times is given up and its alert escalated.
	dbtest.Exec(t, `UPDATE alert_recipients SET attempts = $1, next_attempt_at = now() - interval '1 second' WHERE channel = 'push'`,
		domain.MaxPushAttempts)
	jobs, err := api.store.ClaimPushJobs(ctx, time.Now().Add(time.Second), 5)
	if err != nil || len(jobs) != 0 {
		t.Fatalf("nothing to claim: %+v %v", jobs, err)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM alert_recipients WHERE channel = 'push' AND delivery_status = 'failed'
		AND last_error LIKE 'Gave up after 5 attempts.%'`); n != 1 {
		t.Fatal("the push is given up")
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts WHERE next_escalation_at <= now() + interval '2 seconds'`); n != 1 {
		t.Fatal("the alert is escalated at once")
	}
}

func TestSMSOutboxRecordsWhatWasNotSent(t *testing.T) {
	api := newFullAPI(t)
	ctx := context.Background()
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	pid := patientID(manuel)
	dbtest.Exec(t, `INSERT INTO emergency_contacts (patient_id, full_name, phone, call_priority, notify_by_sms)
		VALUES ($1, 'Ana', '+351913000000', 1, TRUE), ($1, 'Rui', '+351914000000', 2, TRUE)`, pid)
	manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"m1","measured_at":"`+at(time.Now().UTC())+`","value_mg_dl":45}`)
	escalate := func() {
		dbtest.Exec(t, `UPDATE alerts SET next_escalation_at = now() - interval '1 second' WHERE next_escalation_at IS NOT NULL`)
		api.alerts.Escalate(ctx)
	}
	outbox := sms.NewOutbox(api.store, sms.Log{Logger: discard()}, discard())

	escalate() // caregivers: none
	escalate() // Ana
	outbox.Drain(ctx)
	if n := dbtest.Count(t, `SELECT count(*) FROM sms_messages WHERE phone = '+351913000000' AND status = 'failed'
		AND last_error LIKE 'not sent: no SMS provider%'`); n != 1 {
		t.Fatal("without an SMS provider the text is recorded as failed, not as sent")
	}

	escalate() // Rui
	alertID := field(items(manuel.must(200, "GET", "/v1/me/alerts", ""))[0], "id").(string)
	manuel.must(200, "POST", "/v1/me/alerts/"+alertID+"/acknowledge", "")
	outbox.Drain(ctx)
	if n := dbtest.Count(t, `SELECT count(*) FROM sms_messages WHERE phone = '+351914000000' AND status = 'failed'
		AND last_error = 'The alert was closed before the text was sent.'`); n != 1 {
		t.Fatal("a text of an acknowledged alert is not sent")
	}
}

// --- Idempotency keys and barcodes ---------------------------------------------------------------

func TestIdempotencyKeysArePerPatient(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	now := time.Now().UTC().Truncate(time.Minute)

	body := `{"idempotency_key":"same-key","measured_at":"` + at(now) + `","value_mg_dl":120}`
	manuel.must(201, "POST", "/v1/me/glucose-readings", body)
	rosa.must(201, "POST", "/v1/me/glucose-readings", body)
	batch := `{"readings":[` + readingJSON("same-batch-key", now.Add(-5*time.Minute), 110, "") + `]}`
	for _, c := range []*client{manuel, rosa} {
		if res := c.must(200, "POST", "/v1/me/glucose-readings/batch", batch); res["inserted"] != 1.0 {
			t.Fatalf("another patient's key is not a duplicate: %v", res)
		}
	}

	meal := `{"meal_type":"lunch","status":"eaten","idempotency_key":"same-meal"}`
	mine, theirs := manuel.must(201, "POST", "/v1/me/meals", meal), rosa.must(201, "POST", "/v1/me/meals", meal)
	if id(mine) == id(theirs) {
		t.Fatal("two patients, two meals")
	}
	if again := rosa.must(200, "POST", "/v1/me/meals", meal); id(again) != id(theirs) {
		t.Fatal("the same patient and key return the stored meal")
	}
	rosa.must(204, "DELETE", "/v1/me/meals/"+id(theirs), "")
	expectCode(t, rosa, 400, "validation_failed", "POST", "/v1/me/meals", meal)
}

func TestCustomFoodBarcodesArePrivate(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	ana := signUpPatient(t, api, "ana", "1990-01-01")
	food := `{"food_name":"Bolacha da avó","barcode_ean":"5600000000017","servings":[{"serving_description":"100 g","carbs_g":60,"calories_kcal":450}]}`
	manuel.must(201, "POST", "/v1/foods", food)
	theirs := rosa.must(201, "POST", "/v1/foods", food) // no conflict, and no hint that manuel has one
	expectCode(t, manuel, 409, "barcode_in_use", "POST", "/v1/foods", food)
	if got := rosa.must(200, "GET", "/v1/foods/barcode/5600000000017", ""); id(got) != id(theirs) {
		t.Fatalf("rosa finds her own food: %v", got)
	}
	expectCode(t, ana, 404, "not_found", "GET", "/v1/foods/barcode/5600000000017", "")

	// A shared product (Open Food Facts) keeps its barcode for itself.
	ana.must(200, "GET", "/v1/foods/barcode/5601234567890", "")
	expectCode(t, ana, 409, "barcode_in_use", "POST", "/v1/foods",
		`{"food_name":"Cópia","barcode_ean":"5601234567890","servings":[{"serving_description":"100 g","carbs_g":5,"calories_kcal":60}]}`)
}

func TestMatchFoodIsStrict(t *testing.T) {
	api := newFullAPI(t)
	admin, adminID := signIn(t, api, "admin")
	dbtest.Exec(t, `UPDATE users SET is_platform_admin = TRUE WHERE id = $1`, adminID)
	for _, f := range []string{"Arroz cozido simples", "Batata frita caseira (em palitos)", "Batata, fécula", "Porco, bife grelhado",
		"Vaca, bife grelhado", "Sopa de favas"} {
		admin.must(201, "POST", "/v1/admin/foods", `{"food_name":"`+f+`","food_type":"generic",
			"servings":[{"serving_description":"100 g","metric_amount":100,"metric_unit":"g","carbs_g":10,"calories_kcal":100}]}`)
	}
	best := func(name string) string {
		foods, err := api.store.MatchFood(context.Background(), name, 10)
		if err != nil {
			t.Fatal(err)
		}
		if len(foods) == 0 {
			return ""
		}
		return foods[0].Name
	}
	for name, want := range map[string]string{
		"batatas fritas":        "Batata frita caseira (em palitos)",
		"bife de vaca grelhado": "Vaca, bife grelhado",
		"arroz branco cozido":   "Arroz cozido simples",
		"sopa de legumes":       "",
		"com de e":              "",
	} {
		if got := best(name); got != want {
			t.Errorf("MatchFood(%q) = %q, want %q", name, got, want)
		}
	}
}

// --- Quotas, NUL characters, files -------------------------------------------------------------

func uploadRecorder(t *testing.T, api *testAPI, token, mealID string) *httptest.ResponseRecorder {
	var body bytes.Buffer
	w := multipart.NewWriter(&body)
	part, _ := w.CreateFormFile("photo", "prato.png")
	_, _ = part.Write(pngPhoto(t))
	_ = w.Close()
	req := httptest.NewRequest("POST", "/v1/me/meals/"+mealID+"/photos", &body)
	req.Header.Set("Content-Type", w.FormDataContentType())
	req.Header.Set("Authorization", "Bearer "+token)
	rec := httptest.NewRecorder()
	api.ServeHTTP(rec, req)
	return rec
}

func TestQuotas(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	pid := patientID(manuel)
	manuel.must(201, "POST", "/v1/me/consents", `{"consent_type":"external_ai_processing","document_version":"1.0"}`)

	// Photos: 5 per meal, 30 in 24 hours.
	meal := manuel.must(201, "POST", "/v1/me/meals", `{"meal_type":"lunch","status":"eaten"}`)
	for i := 0; i < 5; i++ {
		if rec := uploadRecorder(t, &api, manuel.token, id(meal)); rec.Code != 202 {
			t.Fatalf("photo %d = %d %s", i+1, rec.Code, rec.Body.String())
		}
	}
	if rec := uploadRecorder(t, &api, manuel.token, id(meal)); rec.Code != 409 || !strings.Contains(rec.Body.String(), "invalid_state") {
		t.Fatalf("a sixth photo of the meal = %d %s", rec.Code, rec.Body.String())
	}
	other := manuel.must(201, "POST", "/v1/me/meals", `{"meal_type":"dinner","status":"eaten"}`)
	dbtest.Exec(t, `INSERT INTO meal_photos (meal_id, image_url, analysis_status)
		SELECT $1, '/v1/files/none', 'failed' FROM generate_series(1, 25)`, id(other))
	third := manuel.must(201, "POST", "/v1/me/meals", `{"meal_type":"afternoon_snack","status":"eaten"}`)
	if rec := uploadRecorder(t, &api, manuel.token, id(third)); rec.Code != 429 || rec.Header().Get("Retry-After") != "3600" ||
		!strings.Contains(rec.Body.String(), "rate_limited") {
		t.Fatalf("the 31st photo in 24 hours = %d %q %s", rec.Code, rec.Header().Get("Retry-After"), rec.Body.String())
	}

	// Reports: 20 in 24 hours.
	dbtest.Exec(t, `INSERT INTO clinical_reports (patient_id, period_type, start_date, end_date, generated_by_role,
		time_in_range_percent, time_below_range_percent, time_above_range_percent, mean_glucose_mg_dl)
		SELECT $1, 'day', current_date - 1, current_date - 1, 'patient', 100, 0, 0, 120 FROM generate_series(1, 20)`, pid)
	manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"q1","measured_at":"`+at(time.Now().UTC())+`","value_mg_dl":120}`)
	today := time.Now().In(domain.Lisbon).Format("2006-01-02")
	expectCode(t, manuel, 429, "rate_limited", "POST", "/v1/me/reports", `{"period_type":"day","start_date":"`+today+`","end_date":"`+today+`"}`)

	// Barcode lookups in Open Food Facts: 30 per hour.
	for i := 0; i < 30; i++ {
		expectCode(t, manuel, 404, "not_found", "GET", fmt.Sprintf("/v1/foods/barcode/56000001%05d", i), "")
	}
	expectCode(t, manuel, 429, "rate_limited", "GET", "/v1/foods/barcode/5600000199999", "")

	// Text that PostgreSQL cannot store is a bad request, not a server error.
	expectCode(t, manuel, 400, "invalid_request", "PATCH", "/v1/me/meals/"+id(third), `{"notes":"sopa\u0000"}`)
}

func TestDeletingAMealDeletesItsPhotos(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	manuel.must(201, "POST", "/v1/me/consents", `{"consent_type":"external_ai_processing","document_version":"1.0"}`)
	meal := manuel.must(201, "POST", "/v1/me/meals", `{"meal_type":"lunch","status":"eaten"}`)
	for i := 0; i < 2; i++ {
		if status, out := upload(t, api, manuel.token, id(meal), pngPhoto(t)); status != 202 {
			t.Fatalf("upload = %d %v", status, out)
		}
	}
	manuel.must(204, "DELETE", "/v1/me/meals/"+id(meal), "")
	if n := dbtest.Count(t, `SELECT count(*) FROM stored_files WHERE purpose = 'meal_photo'`); n != 0 {
		t.Fatalf("the images of a deleted meal are erased: %d left", n)
	}
}

func TestPhotoAnalysisStopsWhenTheConsentIsRevoked(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	manuel.must(201, "POST", "/v1/me/consents", `{"consent_type":"external_ai_processing","document_version":"1.0"}`)
	meal := manuel.must(201, "POST", "/v1/me/meals", `{"meal_type":"lunch","status":"eaten"}`)
	_, photo := upload(t, api, manuel.token, id(meal), pngPhoto(t))
	dbtest.Exec(t, `UPDATE consents c SET revoked_at = now() FROM legal_documents d
		WHERE d.id = c.document_id AND d.document_type = 'external_ai_processing'`)
	api.diary.AnalyzePhotos(context.Background())
	if got := manuel.must(200, "GET", "/v1/me/meals/"+id(meal)+"/photos/"+id(photo), ""); got["analysis_status"] != "failed" {
		t.Fatalf("a photo is never sent to the model after the consent is revoked: %v", got)
	}
}

func TestNightscoutSecretOnlyInTheHeader(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	sensor := manuel.must(201, "POST", "/v1/me/devices", `{"device_type":"cgm_sensor","brand_model":"Libre","serial_or_mac":"J1"}`)
	ns := manuel.must(201, "POST", "/v1/me/devices/"+id(sensor)+"/nightscout-secret", "")
	sum := sha1.Sum([]byte(ns["api_secret"].(string)))
	rec := httptest.NewRecorder()
	api.ServeHTTP(rec, httptest.NewRequest("GET", "/v1/nightscout/api/v1/entries.json?token="+hex.EncodeToString(sum[:]), nil))
	if rec.Code != 401 {
		t.Fatalf("a secret in the query string (it ends up in logs) = %d", rec.Code)
	}
}
