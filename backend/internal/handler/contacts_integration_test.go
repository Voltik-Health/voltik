package handler_test

import (
	"context"
	"fmt"
	"slices"
	"strings"
	"testing"
	"time"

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

	// Each number is in the list once.
	expectCode(t, manuel, 409, "contact_exists", "POST", path, `{"full_name":"Joana","phone":"+351 913 456 789"}`)
	expectCode(t, manuel, 409, "contact_exists", "PATCH", path+"/"+id(second), `{"phone":"+351913456789"}`)
	joana.must(201, "POST", path, `{"full_name":"Joana","phone":"+351913456789","notify_by_sms":false}`)

	// A new number, or texts turned on, sends the notice again. It replaces the
	// one that did not go out yet.
	if c := manuel.must(200, "PATCH", path+"/"+id(first), `{"relationship":null}`); c["relationship"] != nil || notices() != 1 {
		t.Fatalf("another change sends nothing: %v", c)
	}
	manuel.must(200, "PATCH", path+"/"+id(second), `{"notify_by_sms":true}`)
	if c := manuel.must(200, "PATCH", path+"/"+id(first), `{"phone":"+351913456780"}`); c["phone"] != "+351913456780" || notices() != 2 {
		t.Fatalf("notices = %d", notices())
	}
	expectCode(t, manuel, 400, "invalid_request", "PATCH", path+"/"+id(first), `{}`)
	expectCode(t, manuel, 400, "validation_failed", "PATCH", path+"/"+id(first), `{"phone":"123"}`)
	expectCode(t, joana, 404, "not_found", "PATCH", path+"/"+id(first), `{"full_name":"X"}`)
	expectCode(t, joana, 404, "not_found", "DELETE", path+"/"+id(first), "")

	// Removing a contact takes back its notice. One that was already tried, and
	// failed for now, is dropped by the outbox instead.
	gone := manuel.must(201, "POST", path, `{"full_name":"Rita Sousa","phone":"+351937654321"}`)
	manuel.must(204, "DELETE", path+"/"+id(gone), "")
	if notices() != 2 {
		t.Fatalf("notices = %d after removing a contact", notices())
	}
	gone = manuel.must(201, "POST", path, `{"full_name":"Rita Sousa","phone":"+351937654321"}`)
	dbtest.Exec(t, `UPDATE sms_messages SET attempts = 1 WHERE emergency_contact_id = $1`, id(gone))
	manuel.must(204, "DELETE", path+"/"+id(gone), "")
	provider := &acceptingSMS{}
	outbox := sms.NewOutbox(api.store, provider, discard())
	outbox.Drain(context.Background())
	if !slices.Equal(provider.to, []string{"+351926789012", "+351913456780"}) {
		t.Fatalf("sent to %v", provider.to)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM sms_messages WHERE purpose = 'contact_notice' AND status = 'failed'
		AND phone = '+351937654321' AND last_error = 'The contact was removed or changed before the text was sent.'`); n != 1 {
		t.Fatalf("dropped %d notices, want 1", n)
	}

	// One notice a day to each number, however many times the texts are turned
	// off and on.
	toggle := func(contact map[string]any) {
		manuel.must(200, "PATCH", path+"/"+id(contact), `{"notify_by_sms":false}`)
		manuel.must(200, "PATCH", path+"/"+id(contact), `{"notify_by_sms":true}`)
	}
	toggle(first)
	toggle(first)
	if n := notices(); n != 3 {
		t.Fatalf("%d notices, want 3: the number already got its notice", n)
	}

	// At most 10 contacts, and at most 5 notices a day: 2 were sent, so only 3
	// of these 8 get one.
	for i := 3; i <= 10; i++ {
		manuel.must(201, "POST", path, fmt.Sprintf(`{"full_name":"Contacto %d","phone":"+3519100000%02d"}`, i, i))
	}
	expectCode(t, manuel, 409, "contact_limit_reached", "POST", path, `{"full_name":"Onze","phone":"+351910000011"}`)
	outbox.Drain(context.Background())
	if want := []string{"+351926789012", "+351913456780", "+351910000003", "+351910000004", "+351910000005"}; !slices.Equal(provider.to, want) {
		t.Fatalf("sent to %v, want %v", provider.to, want)
	}
	dbtest.Exec(t, `UPDATE sms_messages SET created_at = created_at - interval '25 hours'`)
	toggle(first)
	outbox.Drain(context.Background())
	if len(provider.to) != 6 || provider.to[5] != "+351913456780" {
		t.Fatalf("sent to %v: a day later the notices go out again", provider.to)
	}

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

// The texts of a critical alert go before the notices to new contacts, and no
// contact is skipped when the list changes while the alert escalates.
func TestEscalationWhileTheContactsChange(t *testing.T) {
	api := newFullAPI(t)
	ctx := context.Background()
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	const path = "/v1/me/emergency-contacts"
	add := func(name, phone string) map[string]any {
		return manuel.must(201, "POST", path, `{"full_name":"`+name+`","phone":"`+phone+`"}`)
	}
	escalate := func() {
		dbtest.Exec(t, `UPDATE alerts SET next_escalation_at = now() - interval '1 second' WHERE next_escalation_at IS NOT NULL`)
		api.alerts.Escalate(ctx)
	}
	ana := add("Ana", "+351913000001")
	add("Rui", "+351913000002")
	add("Eva", "+351913000003")
	manuel.must(201, "POST", "/v1/me/glucose-readings", `{"idempotency_key":"m1","measured_at":"`+at(time.Now().UTC())+`","value_mg_dl":45}`)
	escalate() // the caregivers: none
	escalate() // Ana

	jobs, err := api.store.ClaimSMSJobs(ctx, time.Now().Add(time.Second), 2)
	if err != nil || len(jobs) != 2 || jobs[0].Notice || jobs[0].Phone != "+351913000001" || !jobs[1].Notice {
		t.Fatalf("the escalation goes before the notices, which were queued first: %+v %v", jobs, err)
	}

	// Ana got the text and is removed: Rui is next, not Eva. Back in the list
	// with the same number, Ana is not texted twice.
	manuel.must(204, "DELETE", path+"/"+id(ana), "")
	escalate()
	add("Ana", "+351913000001")
	escalate()
	escalate()
	for _, phone := range []string{"+351913000001", "+351913000002", "+351913000003"} {
		if n := dbtest.Count(t, `SELECT count(*) FROM sms_messages WHERE purpose = 'escalation' AND phone = $1`, phone); n != 1 {
			t.Errorf("%d escalation texts to %s, want 1", n, phone)
		}
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts WHERE next_escalation_at IS NOT NULL`); n != 0 {
		t.Error("the escalation ends when every contact was texted")
	}
}
