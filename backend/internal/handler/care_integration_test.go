package handler_test

import (
	"context"
	"net/http/httptest"
	"slices"
	"strconv"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/push"
	"github.com/voltik/voltik/backend/internal/sms"
)

// The care team (DVT-87).

// makeClinician gives the user a Voltik clinician profile, as the admin does
// once the licence is checked (there is no endpoint for it in the MVP).
func makeClinician(t *testing.T, userID string) {
	t.Helper()
	dbtest.Exec(t, `INSERT INTO health_professionals (user_id, license_number, specialty_id) VALUES ($1::uuid, 'OM-'||left($1::uuid::text, 8), 1)`, userID)
}

// invite creates an invite as the patient and returns its code.
func invite(c *client, body string) string {
	c.t.Helper()
	return c.must(201, "POST", "/v1/me/care-invites", body)["code"].(string)
}

func TestCareInvites(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	ana, anaID := signIn(t, api, "ana")
	pid := patientID(manuel)

	created := manuel.must(201, "POST", "/v1/me/care-invites", `{"invite_type":"caregiver","permission_level":"alerts_only","relationship":" Filha "}`)
	code := created["code"].(string)
	if len(code) != 8 || strings.ContainsAny(code, "0O1I") || created["relationship"] != "Filha" || created["permission_level"] != "alerts_only" {
		t.Fatalf("invite: %v", created)
	}
	if list := items(manuel.must(200, "GET", "/v1/me/care-invites", "")); len(list) != 1 || id(list[0].(map[string]any)) != id(created) {
		t.Fatalf("the pending invite is listed: %v", list)
	}

	// Ana types the code in lower case, with a dash.
	typed := strings.ToLower(code[:4] + "-" + code[4:])
	accepted := ana.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+typed+`"}`)
	if accepted["patient_id"] != pid || accepted["patient_full_name"] != "Test manuel" || accepted["permission_level"] != "alerts_only" ||
		accepted["link_id"] == nil || accepted["assignment_id"] != nil {
		t.Fatalf("accepted: %v", accepted)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM caregiver_links WHERE patient_id = $1 AND caregiver_user_id = $2
		AND status = 'active' AND permission_level = 'alerts_only' AND relationship = 'Filha'`, pid, anaID); n != 1 {
		t.Fatal("ana is an active caregiver, with the relationship of the invite")
	}
	if list := items(manuel.must(200, "GET", "/v1/me/care-invites", "")); len(list) != 0 {
		t.Fatalf("a used invite is no longer pending: %v", list)
	}
	expectCode(t, ana, 404, "invite_not_found", "POST", "/v1/care-invites/accept", `{"code":"`+code+`"}`)
	expectCode(t, manuel, 409, "invalid_state", "DELETE", "/v1/me/care-invites/"+id(created), "")

	// A new invite changes the level of the link that already exists.
	again := invite(manuel, `{"invite_type":"caregiver","permission_level":"full_access"}`)
	ana.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+again+`"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM caregiver_links WHERE caregiver_user_id = $1 AND permission_level = 'full_access'
		AND relationship = 'Filha'`, anaID); n != 1 {
		t.Fatal("one link, with the new level and the relationship kept")
	}

	// A revoked link is reactivated.
	dbtest.Exec(t, `UPDATE caregiver_links SET status = 'revoked', revoked_at = now(), revocation_reason = 'x' WHERE caregiver_user_id = $1`, anaID)
	ana.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+invite(manuel, `{"invite_type":"caregiver","permission_level":"alerts_and_values"}`)+`"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM caregiver_links WHERE caregiver_user_id = $1 AND status = 'active'
		AND revoked_at IS NULL AND revocation_reason IS NULL AND permission_level = 'alerts_and_values'`, anaID); n != 1 {
		t.Fatal("the revoked link is active again")
	}

	// The patient cannot follow themselves.
	expectCode(t, manuel, 422, "self_link", "POST", "/v1/care-invites/accept",
		`{"code":"`+invite(manuel, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)+`"}`)

	// Rules of the invites.
	for _, body := range []string{
		`{"invite_type":"caregiver"}`,
		`{"invite_type":"caregiver","permission_level":"everything"}`,
		`{"invite_type":"health_professional","permission_level":"alerts_only"}`,
		`{"invite_type":"health_professional","relationship":"Médica"}`,
		`{"invite_type":"friend","permission_level":"alerts_only"}`,
	} {
		expectCode(t, manuel, 400, "validation_failed", "POST", "/v1/me/care-invites", body)
	}
	expectCode(t, ana, 404, "patient_profile_not_found", "POST", "/v1/me/care-invites", `{"invite_type":"health_professional"}`)
	expectCode(t, ana, 400, "validation_failed", "POST", "/v1/care-invites/accept", `{"code":" - "}`)
}

func TestClinicianInvites(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	rita, ritaID := signIn(t, api, "rita")
	pid := patientID(manuel)

	// Before Rita is a clinician the code does not exist for them, and it counts
	// as a wrong one.
	code := invite(manuel, `{"invite_type":"health_professional"}`)
	expectCode(t, rita, 404, "invite_not_found", "POST", "/v1/care-invites/accept", `{"code":"`+code+`"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM failed_code_attempts WHERE user_id = $1`, ritaID); n != 1 {
		t.Fatalf("%d wrong codes, want 1", n)
	}
	makeClinician(t, ritaID)
	accepted := rita.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+code+`"}`)
	if accepted["invite_type"] != "health_professional" || accepted["assignment_id"] == nil || accepted["link_id"] != nil || accepted["permission_level"] != nil {
		t.Fatalf("accepted: %v", accepted)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM patient_professional_assignments a JOIN health_professionals h ON h.id = a.professional_id
		WHERE a.patient_id = $1 AND h.user_id = $2 AND a.status = 'active' AND a.end_date IS NULL`, pid, ritaID); n != 1 {
		t.Fatal("rita follows manuel")
	}

	// An ended follow-up is reactivated by a new invite.
	dbtest.Exec(t, `UPDATE patient_professional_assignments SET status = 'completed', end_date = start_date WHERE patient_id = $1`, pid)
	rita.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+invite(manuel, `{"invite_type":"health_professional"}`)+`"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM patient_professional_assignments WHERE patient_id = $1 AND status = 'active' AND end_date IS NULL`, pid); n != 1 {
		t.Fatal("one follow-up, active again")
	}
}

func TestCareInviteLimitsAndExpiry(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	joana := signUpPatient(t, api, "joana", "1990-05-01")
	ana, _ := signIn(t, api, "ana")

	first := manuel.must(201, "POST", "/v1/me/care-invites", `{"invite_type":"health_professional"}`)
	for range 9 {
		invite(manuel, `{"invite_type":"health_professional"}`)
	}
	expectCode(t, manuel, 409, "invite_limit_reached", "POST", "/v1/me/care-invites", `{"invite_type":"health_professional"}`)
	expectCode(t, joana, 404, "not_found", "DELETE", "/v1/me/care-invites/"+id(first), "")
	manuel.must(204, "DELETE", "/v1/me/care-invites/"+id(first), "")
	expectCode(t, manuel, 404, "not_found", "DELETE", "/v1/me/care-invites/"+id(first), "")
	expectCode(t, ana, 404, "invite_not_found", "POST", "/v1/care-invites/accept", `{"code":"`+first["code"].(string)+`"}`)
	invite(manuel, `{"invite_type":"health_professional"}`) // the cancelled one freed a place

	// The hourly job removes the expired invites: their codes stop working.
	code := invite(joana, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)
	dbtest.Exec(t, `UPDATE care_invites SET created_at = now() - interval '4 days', expires_at = now() - interval '1 hour' WHERE code = $1`, code)
	expectCode(t, ana, 404, "invite_not_found", "POST", "/v1/care-invites/accept", `{"code":"`+code+`"}`)
	api.care.ExpireInvites(context.Background())
	if n := dbtest.Count(t, `SELECT count(*) FROM care_invites WHERE code = $1 AND deleted_at IS NOT NULL`, code); n != 1 {
		t.Fatal("the expired invite is deleted")
	}
}

func TestWrongCodesAreLimited(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	ana, anaID := signIn(t, api, "ana")
	code := invite(manuel, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)

	for i := range 10 {
		wrong := "ZZZZZZZ" + strconv.Itoa(2+i%8)
		if wrong == code {
			wrong = "YYYYYYYY"
		}
		expectCode(t, ana, 404, "invite_not_found", "POST", "/v1/care-invites/accept", `{"code":"`+wrong+`"}`)
	}
	req := httptest.NewRequest("POST", "/v1/care-invites/accept", strings.NewReader(`{"code":"`+code+`"}`))
	req.Header.Set("Authorization", "Bearer "+ana.token)
	req.Header.Set("Content-Type", "application/json")
	rec := httptest.NewRecorder()
	api.ServeHTTP(rec, req)
	if rec.Code != 429 || rec.Header().Get("Retry-After") == "" {
		t.Fatalf("after 10 wrong codes even the right one waits: %d %s", rec.Code, rec.Body.String())
	}
	// An hour later the right code works, and does not count.
	dbtest.Exec(t, `UPDATE failed_code_attempts SET attempted_at = attempted_at - interval '61 minutes' WHERE user_id = $1`, anaID)
	ana.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+code+`"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM failed_code_attempts WHERE user_id = $1 AND attempted_at > now() - interval '1 hour'`, anaID); n != 0 {
		t.Fatalf("%d attempts after a right code", n)
	}

	// Sent at the same time, only 10 codes are tried.
	joana, _ := signIn(t, api, "joana")
	if got := atOnce(15, func() int {
		status, _ := joana.call("POST", "/v1/care-invites/accept", `{"code":"YYYYYYYY"}`)
		return status
	}); !slices.Equal(got, slices.Concat(slices.Repeat([]int{404}, 10), slices.Repeat([]int{429}, 5))) {
		t.Fatalf("15 wrong codes at once: %v", got)
	}
}

// accept makes the client a caregiver or a clinician of the patient and
// returns the acceptance.
func accept(c *client, patient *client, body string) map[string]any {
	c.t.Helper()
	return c.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+invite(patient, body)+`"}`)
}

// audited counts the audit rows of the operation on the patient by the actor.
func audited(t *testing.T, operation, patientID, actor string) int {
	t.Helper()
	return dbtest.Count(t, `SELECT count(*) FROM data_access_audit_log
		WHERE operation = $1 AND target_patient_id = $2 AND actor_user_id = $3`, operation, patientID, actor)
}

func TestCareTeam(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	joana := signUpPatient(t, api, "joana", "1990-05-01")
	ana, anaID := signIn(t, api, "ana")
	rita, ritaID := signIn(t, api, "rita")
	pid := patientID(manuel)
	manuelID := manuel.must(200, "GET", "/v1/me", "")["id"].(string)
	makeClinician(t, ritaID)

	if team := manuel.must(200, "GET", "/v1/me/care-team", ""); len(team["caregivers"].([]any)) != 0 || len(team["clinicians"].([]any)) != 0 {
		t.Fatalf("no one follows manuel yet: %v", team)
	}
	accept(ana, manuel, `{"invite_type":"caregiver","permission_level":"alerts_only","relationship":"Filha"}`)
	accept(rita, manuel, `{"invite_type":"health_professional"}`)

	team := manuel.must(200, "GET", "/v1/me/care-team", "")
	caregivers, clinicians := team["caregivers"].([]any), team["clinicians"].([]any)
	if len(caregivers) != 1 || len(clinicians) != 1 {
		t.Fatalf("team: %v", team)
	}
	link := caregivers[0].(map[string]any)
	if link["user_id"] != anaID || link["full_name"] != "Test ana" || link["relationship"] != "Filha" || link["permission_level"] != "alerts_only" ||
		link["status"] != "active" || link["linked_at"] == nil || link["revoked_at"] != nil || link["revocation_reason"] != nil {
		t.Fatalf("caregiver: %v", link)
	}
	followUp := clinicians[0].(map[string]any)
	if followUp["full_name"] != "Test rita" || followUp["specialty"] != "endocrinology" || followUp["specialty_label"] != "Endocrinologia e Nutrição" ||
		followUp["status"] != "active" || followUp["start_date"] == nil || followUp["end_date"] != nil || followUp["institution"] != "Voltik clinical team" {
		t.Fatalf("clinician: %v", followUp)
	}
	expectCode(t, ana, 404, "patient_profile_not_found", "GET", "/v1/me/care-team", "")

	// The patient changes the level and the relationship (UC063).
	path := "/v1/me/caregivers/" + id(link)
	expectCode(t, manuel, 400, "invalid_request", "PATCH", path, `{}`)
	expectCode(t, manuel, 400, "validation_failed", "PATCH", path, `{"permission_level":"everything"}`)
	expectCode(t, manuel, 400, "validation_failed", "PATCH", path, `{"relationship":"`+strings.Repeat("x", 51)+`"}`)
	expectCode(t, joana, 404, "not_found", "PATCH", path, `{"permission_level":"full_access"}`)
	expectCode(t, ana, 404, "patient_profile_not_found", "PATCH", path, `{"permission_level":"full_access"}`)
	changed := manuel.must(200, "PATCH", path, `{"permission_level":"full_access"}`)
	if changed["permission_level"] != "full_access" || changed["relationship"] != "Filha" || changed["full_name"] != "Test ana" {
		t.Fatalf("the level changes and the relationship stays: %v", changed)
	}
	if changed = manuel.must(200, "PATCH", path, `{"relationship":null}`); changed["relationship"] != nil || changed["permission_level"] != "full_access" {
		t.Fatalf("the relationship is cleared: %v", changed)
	}
	manuel.must(200, "PATCH", path, `{"permission_level":"full_access"}`)
	if n := audited(t, "caregiver_level_changed", pid, manuelID); n != 1 {
		t.Fatalf("only the new level is recorded, once, not %d times", n)
	}

	// The patient revokes the caregiver (UC064): at once, recorded, and only once.
	expectCode(t, joana, 404, "not_found", "POST", path+"/revoke", "")
	expectCode(t, manuel, 400, "validation_failed", "POST", path+"/revoke", `{"reason":"`+strings.Repeat("x", 256)+`"}`)
	manuel.must(204, "POST", path+"/revoke", `{"reason":"  Mudou de casa "}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM caregiver_links WHERE id = $1 AND status = 'revoked'
		AND revoked_at IS NOT NULL AND revocation_reason = 'Mudou de casa'`, id(link)); n != 1 {
		t.Fatal("ana no longer follows manuel")
	}
	manuel.must(204, "POST", path+"/revoke", "")
	if n := audited(t, "caregiver_revoked", pid, manuelID); n != 1 {
		t.Fatalf("one audit row, not %d", n)
	}
	expectCode(t, manuel, 409, "invalid_state", "PATCH", path, `{"permission_level":"alerts_only"}`)
	link = manuel.must(200, "GET", "/v1/me/care-team", "")["caregivers"].([]any)[0].(map[string]any)
	if link["status"] != "revoked" || link["revoked_at"] == nil || link["revocation_reason"] != "Mudou de casa" {
		t.Fatalf("the history keeps the revoked caregiver: %v", link)
	}

	// Without a body there is no reason. The invite may be accepted after the
	// request to revoke began: the link does not end before it starts.
	accept(ana, manuel, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)
	dbtest.Exec(t, `UPDATE caregiver_links SET linked_at = now() + interval '1 minute' WHERE id = $1`, id(link))
	manuel.must(204, "POST", path+"/revoke", "")
	if n := dbtest.Count(t, `SELECT count(*) FROM caregiver_links WHERE id = $1 AND status = 'revoked' AND revocation_reason IS NULL`, id(link)); n != 1 {
		t.Fatal("revoked without a reason")
	}

	// A caregiver who deletes the account has left the care team.
	bruno, _ := signIn(t, api, "bruno")
	left := accept(bruno, manuel, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)["link_id"].(string)
	bruno.must(204, "DELETE", "/v1/me", "")
	expectCode(t, manuel, 404, "not_found", "PATCH", "/v1/me/caregivers/"+left, `{"permission_level":"full_access"}`)
}

// A patient who deletes the account takes the alerts away from the caregivers
// at once, and the pushes and texts still waiting are not sent.
func TestAlertsOfADeletedPatient(t *testing.T) {
	api := newFullAPI(t)
	ctx := context.Background()
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	ana, anaID := signIn(t, api, "ana")
	pid := patientID(manuel)
	accept(ana, manuel, `{"invite_type":"caregiver","permission_level":"alerts_and_values"}`)
	ana.must(201, "POST", "/v1/me/push-tokens", `{"platform":"android","push_token":"fcm-ana"}`)
	dbtest.Exec(t, `UPDATE users SET phone = '+351912000001' WHERE id = $1`, anaID)

	// Waiting to go out: the pushes of an alert, the text to Ana and the notice
	// to a new contact.
	manuel.must(201, "POST", "/v1/me/emergency-contacts", `{"full_name":"Rosa","phone":"+351913000001"}`)
	manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"m1","measured_at":"`+at(time.Now().UTC())+`","value_mg_dl":45}`)
	alertID := field(items(manuel.must(200, "GET", "/v1/me/alerts", ""))[0], "id").(string)
	dbtest.Exec(t, `UPDATE alerts SET next_escalation_at = now() - interval '1 second' WHERE next_escalation_at IS NOT NULL`)
	api.alerts.Escalate(ctx)
	if n := dbtest.Count(t, `SELECT count(*) FROM sms_messages WHERE status = 'pending'`); n != 2 {
		t.Fatalf("%d texts waiting, want 2", n)
	}

	manuel.must(204, "DELETE", "/v1/me", "")
	expectCode(t, ana, 404, "not_found", "POST", "/v1/me/alerts/"+alertID+"/acknowledge", "")
	expectCode(t, ana, 404, "not_found", "POST", "/v1/me/alerts/"+alertID+"/resolve", `{"status":"resolved"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM data_access_audit_log WHERE actor_user_id = $1 AND target_patient_id = $2`, anaID, pid); n != 0 {
		t.Fatalf("%d audit rows, but ana saw nothing", n)
	}
	if users, err := api.store.AlertUsers(ctx, uuid.MustParse(alertID), uuid.Nil); err != nil || len(users) != 0 {
		t.Fatalf("no one hears about the alert any more: %v %v", users, err)
	}

	pushes := &recordingSender{bodies: map[string]string{}}
	push.NewOutbox(api.store, pushes, discard()).Drain(ctx)
	texts := &acceptingSMS{}
	sms.NewOutbox(api.store, texts, discard()).Drain(ctx)
	if len(pushes.bodies) != 0 || len(texts.to) != 0 {
		t.Fatalf("sent %v and texted %v about a deleted account", pushes.bodies, texts.to)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM sms_messages WHERE status = 'failed'
		AND last_error = 'The patient''s account was deleted before the text was sent.'`); n != 2 {
		t.Fatalf("%d texts recorded as not sent, want 2", n)
	}
}

func TestLeaveCaregiving(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	ana, anaID := signIn(t, api, "ana")
	bruno, _ := signIn(t, api, "bruno")
	pid := patientID(manuel)

	path := "/v1/caregiving/" + accept(ana, manuel, `{"invite_type":"caregiver","permission_level":"full_access"}`)["link_id"].(string)
	expectCode(t, bruno, 404, "not_found", "DELETE", path, "")
	expectCode(t, manuel, 404, "not_found", "DELETE", path, "") // the patient revokes instead
	dbtest.Exec(t, `UPDATE caregiver_links SET linked_at = now() + interval '1 minute' WHERE caregiver_user_id = $1`, anaID)
	ana.must(204, "DELETE", path, "")
	if n := dbtest.Count(t, `SELECT count(*) FROM caregiver_links WHERE caregiver_user_id = $1 AND status = 'revoked'
		AND revocation_reason = 'Saída do cuidador'`, anaID); n != 1 {
		t.Fatal("ana left")
	}
	if n := audited(t, "caregiver_revoked", pid, anaID); n != 1 {
		t.Fatalf("one audit row, not %d", n)
	}
	expectCode(t, ana, 404, "not_found", "DELETE", path, "")
}

func TestEndAssignment(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	rita, ritaID := signIn(t, api, "rita")
	ana, anaID := signIn(t, api, "ana")
	pid := patientID(manuel)
	makeClinician(t, ritaID)

	assignment := accept(rita, manuel, `{"invite_type":"health_professional"}`)["assignment_id"].(string)
	path := "/v1/assignments/" + assignment + "/end"
	for _, when := range []string{"now() - interval '1 day'", "now() + interval '2 days'"} {
		dbtest.Exec(t, `INSERT INTO teleconsultations (assignment_id, scheduled_at) VALUES ($1, `+when+`)`, assignment)
	}

	// Only the patient, the clinician and an admin may end it; anyone else gets 404.
	expectCode(t, ana, 404, "not_found", "POST", path, "")
	manuel.must(204, "POST", path, "")
	if n := dbtest.Count(t, `SELECT count(*) FROM patient_professional_assignments WHERE id = $1 AND status = 'completed'
		AND end_date IS NOT NULL AND end_date >= start_date`, assignment); n != 1 {
		t.Fatal("the follow-up is completed")
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM teleconsultations WHERE assignment_id = $1 AND status = 'cancelled' AND scheduled_at > now()`, assignment); n != 1 {
		t.Fatal("the next consultation is cancelled")
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM teleconsultations WHERE assignment_id = $1 AND status = 'scheduled' AND scheduled_at < now()`, assignment); n != 1 {
		t.Fatal("the past one is left as it was")
	}
	expectCode(t, rita, 409, "invalid_state", "POST", path, "")
	followUp := manuel.must(200, "GET", "/v1/me/care-team", "")["clinicians"].([]any)[0].(map[string]any)
	if followUp["status"] != "completed" || followUp["end_date"] == nil {
		t.Fatalf("the history keeps the follow-up: %v", followUp)
	}

	// A new invite starts it again; the clinician transfers it.
	accept(rita, manuel, `{"invite_type":"health_professional"}`)
	rita.must(204, "POST", path, `{"transfer":true}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM patient_professional_assignments WHERE id = $1 AND status = 'transferred'`, assignment); n != 1 {
		t.Fatal("the follow-up is transferred")
	}

	// A platform admin may end it too.
	accept(rita, manuel, `{"invite_type":"health_professional"}`)
	dbtest.Exec(t, `UPDATE users SET is_platform_admin = true WHERE id = $1`, anaID)
	ana.must(204, "POST", path, "")
	if n := dbtest.Count(t, `SELECT count(*) FROM patient_professional_assignments WHERE patient_id = $1 AND status = 'completed'`, pid); n != 1 {
		t.Fatal("the admin ended it")
	}
	for _, by := range []*client{manuel, rita, ana} {
		if n := audited(t, "follow_up_ended", pid, by.must(200, "GET", "/v1/me", "")["id"].(string)); n != 1 {
			t.Fatalf("each one ended it once, recorded %d times", n)
		}
	}
}

// smsBodies accepts every text and keeps what it says.
type smsBodies struct{ bodies []string }

func (*smsBodies) Name() string { return "log" }

func (s *smsBodies) Send(_ context.Context, _, body string) (string, error) {
	s.bodies = append(s.bodies, body)
	return "", nil
}

// A text queued before the caregiver was moved to alerts_only goes out
// without the glucose value.
func TestQueuedTextFollowsTheNewLevel(t *testing.T) {
	api := newFullAPI(t)
	ctx := context.Background()
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	ana, anaID := signIn(t, api, "ana")
	link := accept(ana, manuel, `{"invite_type":"caregiver","permission_level":"full_access"}`)["link_id"].(string)
	dbtest.Exec(t, `UPDATE users SET phone = '+351912000001' WHERE id = $1`, anaID)
	manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"m1","measured_at":"`+at(time.Now().UTC())+`","value_mg_dl":45}`)
	dbtest.Exec(t, `UPDATE alerts SET next_escalation_at = now() - interval '1 second' WHERE next_escalation_at IS NOT NULL`)
	api.alerts.Escalate(ctx)
	manuel.must(200, "PATCH", "/v1/me/caregivers/"+link, `{"permission_level":"alerts_only"}`)

	texts := &smsBodies{}
	sms.NewOutbox(api.store, texts, discard()).Drain(ctx)
	if len(texts.bodies) != 1 || strings.Contains(texts.bodies[0], "mg/dL") {
		t.Fatalf("texts: %v", texts.bodies)
	}
}

// A code longer than the contract allows is a mistake in the request, not one
// of the 10 wrong codes.
func TestCodesThatAreTooLong(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	expectCode(t, manuel, 400, "validation_failed", "POST", "/v1/care-invites/accept", `{"code":"`+strings.Repeat("A", 21)+`"}`)
	expectCode(t, manuel, 400, "validation_failed", "POST", "/v1/me/license", `{"code":"`+strings.Repeat("A", 31)+`"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM failed_code_attempts`); n != 0 {
		t.Fatalf("%d attempts counted, want 0", n)
	}
	expectCode(t, manuel, 404, "invite_not_found", "POST", "/v1/care-invites/accept", `{"code":"`+strings.Repeat("A", 20)+`"}`)
	expectCode(t, manuel, 404, "code_not_found", "POST", "/v1/me/license", `{"code":"`+strings.Repeat("A", 30)+`"}`)
}
