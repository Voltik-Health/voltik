package handler_test

import (
	"context"
	"net/http/httptest"
	"strconv"
	"strings"
	"testing"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
)

// The care team (DVT-87).

// makeClinician gives the user a Voltik clinician profile, as the admin does
// once the licence is checked (there is no endpoint for it in the MVP).
func makeClinician(t *testing.T, userID string) {
	t.Helper()
	dbtest.Exec(t, `INSERT INTO health_professionals (user_id, license_number, specialty_id) VALUES ($1, 'OM-'||left($1::text, 8), 1)`, userID)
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

	code := invite(manuel, `{"invite_type":"health_professional"}`)
	expectCode(t, rita, 403, "forbidden", "POST", "/v1/care-invites/accept", `{"code":"`+code+`"}`)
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
	// An hour later the right code works.
	dbtest.Exec(t, `UPDATE failed_code_attempts SET attempted_at = attempted_at - interval '61 minutes' WHERE user_id = $1`, anaID)
	ana.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+code+`"}`)
}
