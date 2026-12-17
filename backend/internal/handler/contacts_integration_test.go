package handler_test

import (
	"context"
	"fmt"
	"slices"
	"strings"
	"testing"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/sms"
)

// Emergency contacts (DVT-87).

// acceptingSMS is an SMS provider that accepts every text and keeps the
// numbers it went to.
type acceptingSMS struct{ to []string }

func (*acceptingSMS) Name() string { return "log" }

func (s *acceptingSMS) Send(_ context.Context, to, _ string) (string, error) {
	s.to = append(s.to, to)
	return "", nil
}

func TestEmergencyContacts(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	joana := signUpPatient(t, api, "joana", "1990-05-01")
	pid := patientID(manuel)
	dbtest.Exec(t, `UPDATE users SET full_name = 'Manuel Sousa' WHERE id = (SELECT user_id FROM patients WHERE id = $1)`, pid)
	const path = "/v1/me/emergency-contacts"
	notices := func() int {
		return dbtest.Count(t, `SELECT count(*) FROM sms_messages WHERE purpose = 'contact_notice'`)
	}

	// A new contact goes to the end of the list and gets the notice.
	first := manuel.must(201, "POST", path, `{"full_name":" Joana Sousa ","relationship":"Mulher","phone":"+351 913 456 789"}`)
	if first["call_priority"] != 1.0 || first["phone"] != "+351913456789" || first["notify_by_sms"] != true || first["full_name"] != "Joana Sousa" {
		t.Fatalf("contact: %v", first)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM sms_messages WHERE purpose = 'contact_notice' AND emergency_contact_id = $1
		AND phone = '+351913456789' AND alert_id IS NULL AND body LIKE 'Voltik: Manuel Sousa indicou este número%'`, id(first)); n != 1 {
		t.Fatal("the new contact gets the notice")
	}
	second := manuel.must(201, "POST", path, `{"full_name":"Pedro Sousa","phone":"+351926789012","notify_by_sms":false}`)
	if second["call_priority"] != 2.0 || notices() != 1 {
		t.Fatalf("a contact without texts gets no notice: %v", second)
	}
	for _, body := range []string{
		`{"full_name":" ","phone":"+351913456789"}`,
		`{"full_name":"Rui","phone":"913456789"}`,
		`{"full_name":"Rui"}`,
		`{"full_name":"Rui","phone":"+351913456789","relationship":"` + strings.Repeat("x", 51) + `"}`,
	} {
		expectCode(t, manuel, 400, "validation_failed", "POST", path, body)
	}

	// A new number, or texts turned on, sends the notice again.
	if c := manuel.must(200, "PATCH", path+"/"+id(first), `{"relationship":null}`); c["relationship"] != nil || notices() != 1 {
		t.Fatalf("another change sends nothing: %v", c)
	}
	manuel.must(200, "PATCH", path+"/"+id(second), `{"notify_by_sms":true}`)
	if c := manuel.must(200, "PATCH", path+"/"+id(first), `{"phone":"+351913456780"}`); c["phone"] != "+351913456780" || notices() != 3 {
		t.Fatalf("notices = %d", notices())
	}
	expectCode(t, manuel, 400, "invalid_request", "PATCH", path+"/"+id(first), `{}`)
	expectCode(t, manuel, 400, "validation_failed", "PATCH", path+"/"+id(first), `{"phone":"123"}`)
	expectCode(t, joana, 404, "not_found", "PATCH", path+"/"+id(first), `{"full_name":"X"}`)
	expectCode(t, joana, 404, "not_found", "DELETE", path+"/"+id(first), "")

	// The outbox sends the notices, but not to an old number or to a contact
	// that was removed.
	gone := manuel.must(201, "POST", path, `{"full_name":"Rita Sousa","phone":"+351937654321"}`)
	manuel.must(204, "DELETE", path+"/"+id(gone), "")
	provider := &acceptingSMS{}
	sms.NewOutbox(api.store, provider, discard()).Drain(context.Background())
	if !slices.Equal(provider.to, []string{"+351926789012", "+351913456780"}) {
		t.Fatalf("sent to %v", provider.to)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM sms_messages WHERE purpose = 'contact_notice' AND status = 'failed'
		AND phone IN ('+351913456789', '+351937654321')
		AND last_error = 'The contact was removed or changed before the text was sent.'`); n != 2 {
		t.Fatalf("dropped %d notices, want 2", n)
	}

	// At most 10 contacts.
	for i := 3; i <= 10; i++ {
		manuel.must(201, "POST", path, fmt.Sprintf(`{"full_name":"Contacto %d","phone":"+3519100000%02d","notify_by_sms":false}`, i, i))
	}
	expectCode(t, manuel, 409, "contact_limit_reached", "POST", path, `{"full_name":"Onze","phone":"+351910000011"}`)

	// Removing one moves the ones after it up.
	manuel.must(204, "DELETE", path+"/"+id(second), "")
	list := items(manuel.must(200, "GET", path, ""))
	if len(list) != 9 || field(list[1], "full_name") != "Contacto 3" {
		t.Fatalf("list: %v", list)
	}
	ids := make([]string, len(list)) // the list upside down
	for i, c := range list {
		if field(c, "call_priority") != float64(i+1) {
			t.Fatalf("priorities 1..9: %v", list)
		}
		ids[len(list)-1-i] = `"` + id(c.(map[string]any)) + `"`
	}

	// A new order has every contact, once.
	order := func(ids ...string) string { return `{"contact_ids":[` + strings.Join(ids, ",") + `]}` }
	reordered := items(manuel.must(200, "PUT", path+"/order", order(ids...)))
	if id(reordered[0].(map[string]any)) != id(list[8].(map[string]any)) || field(reordered[0], "call_priority") != 1.0 ||
		field(reordered[8], "full_name") != "Joana Sousa" {
		t.Fatalf("reordered: %v", reordered)
	}
	expectCode(t, manuel, 409, "list_outdated", "PUT", path+"/order", order(ids[:8]...))
	expectCode(t, manuel, 409, "list_outdated", "PUT", path+"/order", order(append(ids[:8:8], `"`+uuid.NewString()+`"`)...))
	expectCode(t, manuel, 400, "validation_failed", "PUT", path+"/order", order(append(ids[:8:8], ids[0])...))
	expectCode(t, joana, 409, "list_outdated", "PUT", path+"/order", order(ids...))

	// Only caregivers with full_access read them, and the audit log records it.
	ana, anaID := signIn(t, api, "ana")
	bruno, _ := signIn(t, api, "bruno")
	rita, ritaID := signIn(t, api, "rita")
	makeClinician(t, ritaID)
	accept(ana, manuel, `{"invite_type":"caregiver","permission_level":"full_access"}`)
	accept(bruno, manuel, `{"invite_type":"caregiver","permission_level":"alerts_and_values"}`)
	accept(rita, manuel, `{"invite_type":"health_professional"}`)
	patientPath := "/v1/patients/" + pid + "/emergency-contacts"
	if n := len(items(ana.must(200, "GET", patientPath, ""))); n != 9 || audited(t, "emergency_contacts_view", pid, anaID) != 1 {
		t.Fatalf("ana reads %d contacts, or the read is not recorded", n)
	}
	expectCode(t, bruno, 404, "not_found", "GET", patientPath, "")
	expectCode(t, rita, 404, "not_found", "GET", patientPath, "")
	expectCode(t, ana, 404, "patient_profile_not_found", "GET", path, "")
}
