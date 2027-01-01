package handler_test

import (
	"context"
	"maps"
	"regexp"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
)

// Messages and teleconsultations (DVT-89). In followedPatients, Rita is
// Rosa's clinician and Ana her caregiver. No clinician follows Manuel.

// sentPushes keeps the pushes, and sends them before the request answers.
type sentPushes struct {
	mu   sync.Mutex
	last map[string]map[string]string // by user
}

func (p *sentPushes) Go(_ string, task func()) { task() }

func (p *sentPushes) Notify(_ context.Context, userIDs []uuid.UUID, data map[string]string) {
	p.mu.Lock()
	defer p.mu.Unlock()
	if p.last == nil {
		p.last = map[string]map[string]string{}
	}
	for _, u := range userIDs {
		p.last[u.String()] = data
	}
}

// expect checks that the last push of the user is exactly this one, with
// nothing that could show on a locked screen, and forgets it.
func (p *sentPushes) expect(t *testing.T, userID string, want map[string]string) {
	t.Helper()
	p.mu.Lock()
	defer p.mu.Unlock()
	if !maps.Equal(p.last[userID], want) {
		t.Fatalf("push = %v, want %v", p.last[userID], want)
	}
	delete(p.last, userID)
}

func userOf(c *client) string { return id(c.must(200, "GET", "/v1/me", "")) }

// report makes a report of yesterday and today.
func report(c *client) string {
	c.t.Helper()
	today := domain.LisbonDate(time.Now())
	return id(c.must(201, "POST", "/v1/me/reports", `{"period_type":"custom","start_date":"`+today.AddDate(0, 0, -1).Format(time.DateOnly)+
		`","end_date":"`+today.Format(time.DateOnly)+`"}`))
}

func only(t *testing.T, list map[string]any) map[string]any {
	t.Helper()
	if n := len(items(list)); n != 1 {
		t.Fatalf("%d items, want 1: %v", n, list)
	}
	return items(list)[0].(map[string]any)
}

func TestConversation(t *testing.T) {
	f := newFollowedPatients(t)
	thread := "/v1/conversations/" + f.assignment + "/messages"
	rosaUser := userOf(f.rosa)

	// Before the first message both sides see the conversation, empty.
	c := only(t, f.rosa.must(200, "GET", "/v1/me/conversations", ""))
	if id(c) != f.assignment || c["my_role"] != "patient" || c["professional_full_name"] != "Test rita" || c["active"] != true ||
		c["unread_count"] != 0.0 || c["last_message"] != nil {
		t.Fatalf("rosa's conversation: %v", c)
	}
	c = only(t, f.rita.must(200, "GET", "/v1/me/conversations", ""))
	if c["my_role"] != "professional" || c["patient_full_name"] != "Rosa Gonçalves" || c["patient_id"] != f.rosaID {
		t.Fatalf("rita's conversation: %v", c)
	}
	if audited(t, "conversation_view", f.rosaID, f.ritaID) != 0 || dbtest.Count(t, `SELECT count(*) FROM chat_conversations`) != 0 {
		t.Fatal("there is nothing to read yet")
	}

	// Rosa sends a report. Rita gets a push with ids only.
	rep := report(f.rosa)
	first := f.rosa.must(201, "POST", thread, `{"body":" Segue o relatório. ","attached_report_id":"`+rep+`"}`)
	if first["body"] != "Segue o relatório." || first["sender_role"] != "patient" || first["attachment_type"] != "clinical_report_pdf" ||
		field(first["attached_report"], "id") != rep || first["read_at"] != nil {
		t.Fatalf("message: %v", first)
	}
	f.api.pushes.expect(t, f.ritaID, map[string]string{"type": "chat_message", "conversation_id": f.assignment, "recipient_role": "professional"})
	second := f.rosa.must(201, "POST", thread, `{"body":"Obrigada."}`)
	if second["attachment_type"] != "none" || second["attached_report"] != nil {
		t.Fatalf("message: %v", second)
	}

	// Rita sees two unread messages, and the read of the last one is recorded.
	c = only(t, f.rita.must(200, "GET", "/v1/me/conversations", ""))
	if c["unread_count"] != 2.0 || field(c["last_message"], "body") != "Obrigada." {
		t.Fatalf("rita's conversation: %v", c)
	}
	if audited(t, "conversation_view", f.rosaID, f.ritaID) != 1 {
		t.Fatal("the last message is part of the conversation")
	}
	dbtest.Exec(t, `TRUNCATE data_access_audit_log`)

	// Reading the conversation is recorded once in 5 minutes, and does not mark
	// it as read. The report opens.
	page := f.rita.must(200, "GET", thread, "")
	if list := items(page); len(list) != 2 || id(list[0].(map[string]any)) != id(first) || page["has_more"] != false || page["read_up_to"] != nil {
		t.Fatalf("page: %v", page)
	}
	if next := items(f.rita.must(200, "GET", thread+"?after="+id(first), "")); len(next) != 1 || id(next[0].(map[string]any)) != id(second) {
		t.Fatalf("after the first: %v", next)
	}
	if n := audited(t, "conversation_view", f.rosaID, f.ritaID); n != 1 {
		t.Fatalf("%d audit rows, want 1", n)
	}
	f.rita.must(200, "GET", "/v1/reports/"+rep+"/pdf", "")
	if c = only(t, f.rita.must(200, "GET", "/v1/me/conversations", "")); c["unread_count"] != 2.0 {
		t.Fatalf("still unread: %v", c)
	}
	f.rita.must(204, "POST", "/v1/conversations/"+f.assignment+"/read", "")
	if c = only(t, f.rita.must(200, "GET", "/v1/me/conversations", "")); c["unread_count"] != 0.0 {
		t.Fatalf("all read: %v", c)
	}

	// Rosa sees that Rita read them, and has the answer to read.
	f.rita.must(201, "POST", thread, `{"body":"Está melhor. Falamos na consulta."}`)
	f.api.pushes.expect(t, rosaUser, map[string]string{"type": "chat_message", "conversation_id": f.assignment, "recipient_role": "patient"})
	page = f.rosa.must(200, "GET", thread+"?after="+id(second), "")
	if answer := only(t, page); answer["sender_role"] != "professional" || answer["read_at"] != nil || page["read_up_to"] != second["sent_at"] {
		t.Fatalf("answer: %v", page)
	}
	if c = only(t, f.rosa.must(200, "GET", "/v1/me/conversations", "")); c["unread_count"] != 1.0 {
		t.Fatalf("rosa's unread: %v", c)
	}
	if audited(t, "conversation_view", f.rosaID, rosaUser) != 0 {
		t.Fatal("patients' reads of their own messages are not recorded")
	}

	// A report Rosa deletes leaves the message without it.
	f.rosa.must(204, "DELETE", "/v1/me/reports/"+rep, "")
	gone := items(f.rita.must(200, "GET", thread, ""))[0]
	if field(gone, "attached_report") != nil || field(gone, "attachment_type") != "clinical_report_pdf" {
		t.Fatalf("deleted report: %v", gone)
	}

	// Pages of 200.
	dbtest.Exec(t, `INSERT INTO chat_messages (conversation_id, sender_role, body, sent_at)
		SELECT c.id, 'patient', 'n'||n, now() + n * interval '1 millisecond' FROM chat_conversations c, generate_series(1, 200) n`)
	page = f.rosa.must(200, "GET", thread, "")
	list := items(page)
	if len(list) != 200 || page["has_more"] != true {
		t.Fatalf("%d messages, has_more %v", len(list), page["has_more"])
	}
	page = f.rosa.must(200, "GET", thread+"?after="+id(list[199].(map[string]any)), "")
	if len(items(page)) != 3 || page["has_more"] != false {
		t.Fatalf("last page: %v", page)
	}
}

// A patient only writes to a clinician who follows them, and only sends
// their own reports.
func TestMessagesNeedAnActiveFollowUp(t *testing.T) {
	f := newFollowedPatients(t)
	conversation := "/v1/conversations/" + f.assignment
	thread := conversation + "/messages"
	hello := `{"body":"Olá"}`

	bruno, brunoID := signIn(t, f.api, "bruno")
	makeClinician(t, brunoID)
	for name, c := range map[string]*client{"another patient": f.manuel, "a caregiver": f.ana, "another clinician": bruno} {
		if status, _ := c.call("POST", thread, hello); status != 404 {
			t.Errorf("%s sent a message: %d", name, status)
		}
		if status, _ := c.call("GET", thread, ""); status != 404 {
			t.Errorf("%s read the messages: %d", name, status)
		}
		if status, _ := c.call("POST", conversation+"/read", ""); status != 404 {
			t.Errorf("%s marked them as read: %d", name, status)
		}
		if n := len(items(c.must(200, "GET", "/v1/me/conversations", ""))); n != 0 {
			t.Errorf("%s has %d conversations", name, n)
		}
	}

	// Manuel's report, in Rosa's conversation.
	manuels := report(f.manuel)
	for _, c := range []*client{f.rosa, f.rita} {
		expectCode(t, c, 400, "validation_failed", "POST", thread, `{"body":"Olá","attached_report_id":"`+manuels+`"}`)
	}
	deleted := report(f.rosa)
	f.rosa.must(204, "DELETE", "/v1/me/reports/"+deleted, "")
	expectCode(t, f.rosa, 400, "validation_failed", "POST", thread, `{"body":"Olá","attached_report_id":"`+deleted+`"}`)
	for _, body := range []string{`{"body":" "}`, `{"body":"` + strings.Repeat("a", 2001) + `"}`} {
		expectCode(t, f.rosa, 400, "validation_failed", "POST", thread, body)
	}
	if dbtest.Count(t, `SELECT count(*) FROM chat_messages`) != 0 {
		t.Fatal("a refused message was saved")
	}
	expectCode(t, f.rosa, 400, "validation_failed", "GET", thread+"?after="+manuels, "")

	// The follow-up ends: Rosa keeps the history, Rita loses it at once.
	f.rosa.must(201, "POST", thread, hello)
	f.rosa.must(204, "POST", "/v1/assignments/"+f.assignment+"/end", "")
	expectCode(t, f.rosa, 409, "invalid_state", "POST", thread, hello)
	if c := only(t, f.rosa.must(200, "GET", "/v1/me/conversations", "")); c["active"] != false {
		t.Fatalf("ended: %v", c)
	}
	only(t, f.rosa.must(200, "GET", thread, ""))
	expectCode(t, f.rita, 404, "not_found", "GET", thread, "")
	expectCode(t, f.rita, 404, "not_found", "POST", thread, hello)
	if n := len(items(f.rita.must(200, "GET", "/v1/me/conversations", ""))); n != 0 {
		t.Fatal("rita still sees the conversation")
	}
}

// nextSlots are the slots of a weekday at least two days from now, and its date.
func nextSlots() ([]time.Time, string) {
	day := domain.LisbonDate(time.Now()).AddDate(0, 0, 2)
	for len(domain.ConsultationSlots(day)) == 0 {
		day = day.AddDate(0, 0, 1)
	}
	return domain.ConsultationSlots(day), day.Format(time.DateOnly)
}

func TestTeleconsultations(t *testing.T) {
	f := newFollowedPatients(t)
	rita := dbProfessional(t, f)
	slots, day := nextSlots()
	const list = "/v1/me/teleconsultations"
	free := list + "/slots?professional_id=" + rita + "&date="
	book := func(at time.Time) string {
		return `{"professional_id":"` + rita + `","scheduled_at":"` + at.UTC().Format(time.RFC3339) + `"}`
	}

	// Only with a clinician who follows the patient.
	expectCode(t, f.manuel, 404, "not_found", "POST", list, book(slots[0]))
	expectCode(t, f.manuel, 404, "not_found", "GET", free+day, "")
	expectCode(t, f.ana, 404, "patient_profile_not_found", "POST", list, book(slots[0]))
	expectCode(t, f.ana, 404, "patient_profile_not_found", "GET", free+day, "")
	if dbtest.Count(t, `SELECT count(*) FROM teleconsultations`) != 0 {
		t.Fatal("a refused booking was saved")
	}

	if s := f.rosa.must(200, "GET", free+day, ""); len(items(s)) != 16 || items(s)[0] != at(slots[0]) || s["duration_minutes"] != 30.0 {
		t.Fatalf("free slots: %v", s)
	}
	sunday, _ := time.Parse(time.DateOnly, day)
	for sunday.Weekday() != time.Sunday {
		sunday = sunday.AddDate(0, 0, 1)
	}
	for _, empty := range []string{sunday.Format(time.DateOnly), "2020-01-06", "2099-01-05"} {
		if n := len(items(f.rosa.must(200, "GET", free+empty, ""))); n != 0 {
			t.Errorf("%s: %d slots", empty, n)
		}
	}
	for _, wrong := range []time.Time{slots[0].Add(10 * time.Minute), slots[0].Add(-time.Hour), slots[0].AddDate(-1, 0, 0), slots[0].AddDate(0, 0, 28)} {
		expectCode(t, f.rosa, 400, "validation_failed", "POST", list, book(wrong))
	}

	// Rosa books. The room is closed, and both see the consultation.
	booked := f.rosa.must(201, "POST", list, book(slots[2]))
	if booked["status"] != "scheduled" || booked["consultation_type"] != "video" || booked["my_role"] != "patient" ||
		booked["join_url"] != nil || booked["join_opens_at"] != at(slots[2].Add(-10*time.Minute)) || booked["assignment_id"] != f.assignment {
		t.Fatalf("booked: %v", booked)
	}
	f.api.pushes.expect(t, f.ritaID, map[string]string{"type": "teleconsultation_changed", "event": "booked", "teleconsultation_id": id(booked), "recipient_role": "professional"})
	if n := len(items(f.rosa.must(200, "GET", free+day, ""))); n != 15 {
		t.Fatalf("%d free slots, want 15", n)
	}
	expectCode(t, f.rosa, 409, "slot_taken", "POST", list, book(slots[2]))
	agenda := only(t, f.rita.must(200, "GET", list+"?from="+at(slots[0])+"&to="+at(slots[15]), ""))
	if agenda["my_role"] != "professional" || agenda["patient_full_name"] != "Rosa Gonçalves" {
		t.Fatalf("agenda: %v", agenda)
	}
	if audited(t, "teleconsultation_view", f.rosaID, f.ritaID) != 1 {
		t.Fatal("the clinician's agenda is a read of the patient's data")
	}
	if n := len(items(f.rita.must(200, "GET", list+"?to="+at(slots[2]), ""))); n != 0 {
		t.Fatal("to is exclusive")
	}
	expectCode(t, f.rita, 400, "validation_failed", "GET", list+"?from="+at(slots[2])+"&to="+at(slots[2]), "")

	// Of many bookings of a slot at the same time, by two patients, one goes through.
	accept(f.rita, f.manuel, `{"invite_type":"health_professional"}`)
	clients, turn := []*client{f.rosa, f.manuel}, make(chan int, 6)
	for i := range 6 {
		turn <- i % 2
	}
	got := atOnce(6, func() int { status, _ := clients[<-turn].call("POST", list, book(slots[5])); return status })
	if got[0] != 201 || got[1] != 409 || got[5] != 409 {
		t.Fatalf("statuses = %v", got)
	}

	// Cancelling frees the slot and tells the other side.
	expectCode(t, f.ana, 404, "not_found", "POST", "/v1/teleconsultations/"+id(booked)+"/cancel", "")
	expectCode(t, f.manuel, 404, "not_found", "POST", "/v1/teleconsultations/"+id(booked)+"/cancel", "")
	f.rita.must(204, "POST", "/v1/teleconsultations/"+id(booked)+"/cancel", "")
	f.api.pushes.expect(t, userOf(f.rosa), map[string]string{"type": "teleconsultation_changed", "event": "cancelled", "teleconsultation_id": id(booked), "recipient_role": "patient"})
	expectCode(t, f.rosa, 409, "invalid_state", "POST", "/v1/teleconsultations/"+id(booked)+"/cancel", "")
	f.rosa.must(201, "POST", list, book(slots[2]))

	// Ending the follow-up cancels what was booked, and the clinician loses it.
	f.rosa.must(204, "POST", "/v1/assignments/"+f.assignment+"/end", "")
	expectCode(t, f.rosa, 404, "not_found", "POST", list, book(slots[8]))
	for _, x := range items(f.rosa.must(200, "GET", list, "")) {
		if field(x, "status") != "cancelled" {
			t.Fatalf("after the end: %v", x)
		}
	}
	for _, x := range items(f.rita.must(200, "GET", list, "")) {
		if field(x, "patient_id") == f.rosaID {
			t.Fatalf("rita still sees %v", x)
		}
	}
}

// The room closes for both sides when the follow-up ends in the middle of the
// consultation.
func TestVideoRoomClosesWithTheFollowUp(t *testing.T) {
	f := newFollowedPatients(t)
	slots, _ := nextSlots()
	const list = "/v1/me/teleconsultations"
	booked := f.rosa.must(201, "POST", list, `{"professional_id":"`+dbProfessional(t, f)+`","scheduled_at":"`+at(slots[0])+`"}`)
	dbtest.Exec(t, `UPDATE teleconsultations SET scheduled_at = now() - interval '5 minutes'`)
	f.rita.must(200, "PATCH", "/v1/teleconsultations/"+id(booked), `{"status":"in_progress"}`)
	if x := only(t, f.rosa.must(200, "GET", list, "")); x["join_url"] == nil {
		t.Fatalf("the room is open: %v", x)
	}
	f.rita.must(204, "POST", "/v1/assignments/"+f.assignment+"/end", "")
	if x := only(t, f.rosa.must(200, "GET", list, "")); x["join_url"] != nil {
		t.Fatalf("after the follow-up ended: %v", x)
	}
	if n := len(items(f.rita.must(200, "GET", list, ""))); n != 0 {
		t.Fatal("rita still sees the consultation")
	}
}

// A patient has at most 3 consultations to come, also when they are booked at
// the same time. The ones that started or were cancelled do not count.
func TestConsultationLimit(t *testing.T) {
	f := newFollowedPatients(t)
	rita := dbProfessional(t, f)
	slots, _ := nextSlots()
	const list = "/v1/me/teleconsultations"
	book := func(i int) string { return `{"professional_id":"` + rita + `","scheduled_at":"` + at(slots[i]) + `"}` }

	turn := make(chan int, 6)
	for i := range 6 {
		turn <- i
	}
	got := atOnce(6, func() int { status, _ := f.rosa.call("POST", list, book(<-turn)); return status })
	if got[2] != 201 || got[3] != 409 || dbtest.Count(t, `SELECT count(*) FROM teleconsultations`) != 3 {
		t.Fatalf("statuses = %v", got)
	}
	expectCode(t, f.rosa, 409, "consultation_limit_reached", "POST", list, book(10))
	accept(f.rita, f.manuel, `{"invite_type":"health_professional"}`)
	f.manuel.must(201, "POST", list, book(10)) // each patient has their own limit

	first := id(items(f.rosa.must(200, "GET", list, ""))[0].(map[string]any))
	f.rosa.must(204, "POST", "/v1/teleconsultations/"+first+"/cancel", "")
	second := f.rosa.must(201, "POST", list, book(11))
	expectCode(t, f.rosa, 409, "consultation_limit_reached", "POST", list, book(12))
	dbtest.Exec(t, `UPDATE teleconsultations SET scheduled_at = now() - interval '5 minutes' WHERE id = '`+id(second)+`'`)
	f.rosa.must(201, "POST", list, book(12))
}

// One side of a conversation sends at most 20 messages in a minute.
// A patient who deletes the account leaves the hour of the clinician free.
func TestDeletedPatientFreesTheSlot(t *testing.T) {
	f := newFollowedPatients(t)
	slots, _ := nextSlots()
	f.rosa.must(201, "POST", "/v1/me/teleconsultations", `{"professional_id":"`+dbProfessional(t, f)+`","scheduled_at":"`+at(slots[0])+`"}`)
	f.rosa.must(204, "DELETE", "/v1/me", "")
	if n := dbtest.Count(t, `SELECT count(*) FROM teleconsultations WHERE status = 'cancelled'`); n != 1 {
		t.Fatal("the consultation must be cancelled")
	}
}

func TestMessageLimit(t *testing.T) {
	f := newFollowedPatients(t)
	thread := "/v1/conversations/" + f.assignment + "/messages"
	hello := `{"body":"Olá"}`
	for range 19 {
		f.rosa.must(201, "POST", thread, hello)
	}
	if got := atOnce(3, func() int { status, _ := f.rosa.call("POST", thread, hello); return status }); got[0] != 201 || got[1] != 429 {
		t.Fatalf("statuses = %v", got)
	}
	expectCode(t, f.rosa, 429, "rate_limited", "POST", thread, hello)
	f.rita.must(201, "POST", thread, hello) // the other side still answers
	dbtest.Exec(t, `UPDATE chat_messages SET sent_at = sent_at - interval '1 minute'`)
	f.rosa.must(201, "POST", thread, hello)
}

func dbProfessional(t *testing.T, f followedPatients) string {
	t.Helper()
	return only(t, f.rosa.must(200, "GET", "/v1/me/conversations", ""))["professional_id"].(string)
}

// The day of the consultation: the room opens, the clinician writes the notes
// and closes it.
func TestTeleconsultationDay(t *testing.T) {
	f := newFollowedPatients(t)
	slots, _ := nextSlots()
	booked := f.rosa.must(201, "POST", "/v1/me/teleconsultations", `{"professional_id":"`+dbProfessional(t, f)+`","scheduled_at":"`+at(slots[0])+`"}`)
	path := "/v1/teleconsultations/" + id(booked)
	expectCode(t, f.rita, 409, "invalid_state", "PATCH", path, `{"status":"in_progress"}`)

	dbtest.Exec(t, `UPDATE teleconsultations SET scheduled_at = now() + interval '9 minutes'`)
	url := only(t, f.rosa.must(200, "GET", "/v1/me/teleconsultations", ""))["join_url"]
	if s, _ := url.(string); !regexp.MustCompile(`^https://video\.test/voltik-[0-9a-f]{32}$`).MatchString(s) {
		t.Fatalf("join_url = %v", url)
	}
	if same := only(t, f.rita.must(200, "GET", "/v1/me/teleconsultations", ""))["join_url"]; same != url {
		t.Fatalf("both enter the same room: %v and %v", url, same)
	}

	f.rita.must(200, "PATCH", path, `{"status":"in_progress"}`)
	expectCode(t, f.rosa, 409, "invalid_state", "POST", path+"/cancel", "")
	expectCode(t, f.rosa, 404, "not_found", "PATCH", path, `{"clinical_notes":"Eu escrevo"}`)
	expectCode(t, f.manuel, 404, "not_found", "PATCH", path, `{"status":"completed"}`)
	expectCode(t, f.rita, 400, "invalid_request", "PATCH", path, `{}`)
	expectCode(t, f.rita, 400, "validation_failed", "PATCH", path, `{"status":"cancelled"}`)
	done := f.rita.must(200, "PATCH", path, `{"status":"completed","clinical_notes":"Rever em 3 meses."}`)
	if done["status"] != "completed" || done["clinical_notes"] != "Rever em 3 meses." || done["join_url"] != nil {
		t.Fatalf("done: %v", done)
	}
	f.rita.must(200, "PATCH", path, `{"clinical_notes":"Rever em 3 meses."}`) // the same notes: no new row
	if audited(t, "clinical_notes_change", f.rosaID, f.ritaID) != 1 || audited(t, "teleconsultation_view", f.rosaID, f.ritaID) != 1 {
		t.Fatal("the change of the notes is recorded")
	}
	if x := only(t, f.rosa.must(200, "GET", "/v1/me/teleconsultations", "")); x["clinical_notes"] != "Rever em 3 meses." {
		t.Fatalf("the patient sees the notes: %v", x)
	}
}
