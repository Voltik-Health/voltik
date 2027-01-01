package domain

import (
	"errors"
	"strings"
	"testing"
	"time"
)

func TestConsultationSlots(t *testing.T) {
	monday := time.Date(2026, 10, 19, 0, 0, 0, 0, time.UTC) // summer time: Lisbon is UTC+1
	slots := ConsultationSlots(monday)
	if len(slots) != 16 || !slots[0].Equal(time.Date(2026, 10, 19, 8, 0, 0, 0, time.UTC)) ||
		!slots[15].Equal(time.Date(2026, 10, 19, 15, 30, 0, 0, time.UTC)) {
		t.Fatalf("slots = %v", slots)
	}
	if winter := ConsultationSlots(monday.AddDate(0, 0, 7)); !winter[0].Equal(time.Date(2026, 10, 26, 9, 0, 0, 0, time.UTC)) {
		t.Fatalf("09:00 in Portugal after the clocks change: %v", winter[0])
	}
	if ConsultationSlots(monday.AddDate(0, 0, -1)) != nil || ConsultationSlots(monday.AddDate(0, 0, -2)) != nil {
		t.Fatal("no slots at the weekend")
	}

	now := slots[3]
	for name, c := range map[string]struct {
		at time.Time
		ok bool
	}{
		"a slot": {slots[4], true}, "a slot in another zone": {slots[4].UTC(), true}, "now": {slots[3], false}, "the past": {slots[0], false},
		"half a slot": {slots[4].Add(15 * time.Minute), false}, "17:00": {slots[15].Add(30 * time.Minute), false},
		"Saturday": {slots[4].AddDate(0, 0, 5), false}, "4 weeks from now": {ConsultationSlots(monday.AddDate(0, 0, 28))[15], true},
		"the day after the 4 weeks": {ConsultationSlots(monday.AddDate(0, 0, 29))[0], false}, "2099": {ConsultationSlots(time.Date(2099, 1, 5, 0, 0, 0, 0, time.UTC))[0], false},
	} {
		if err := CheckSlot(c.at, now); (err == nil) != c.ok {
			t.Errorf("%s: %v", name, err)
		}
	}
	for day, want := range map[int]int{0: 12, 1: 16, 5: 0, 28: 16, 29: 0, -1: 0} {
		if n := len(BookableSlots(monday.AddDate(0, 0, day), now)); n != want {
			t.Errorf("%d days from now: %d slots to book, want %d", day, n, want)
		}
	}
}

func TestVideoRoomOpensTenMinutesBefore(t *testing.T) {
	token := strings.Repeat("a", 32)
	start := time.Date(2026, 10, 19, 9, 30, 0, 0, time.UTC)
	for _, c := range []struct {
		status string
		at     time.Duration
		open   bool
	}{
		{ConsultationScheduled, -10*time.Minute - time.Second, false}, {ConsultationScheduled, -10 * time.Minute, true},
		{ConsultationInProgress, 59 * time.Minute, true}, {ConsultationInProgress, time.Hour, false},
		{ConsultationCancelled, 0, false}, {ConsultationCompleted, 0, false}, {ConsultationNoShow, 0, false},
	} {
		x := Teleconsultation{ScheduledAt: start, Status: c.status, RoomToken: &token, FollowUp: FollowUp{Active: true}}
		url := x.JoinURL("https://video.test", start.Add(c.at))
		if (url != nil) != c.open || (url != nil && *url != "https://video.test/voltik-"+token) {
			t.Errorf("%s at %v: %v", c.status, c.at, url)
		}
		x.FollowUp.Active = false
		if url := x.JoinURL("https://video.test", start.Add(c.at)); url != nil {
			t.Errorf("%s at %v, after the follow-up ended: %v", c.status, c.at, *url)
		}
	}
}

func TestTeleconsultationChanges(t *testing.T) {
	start := time.Date(2026, 10, 19, 9, 30, 0, 0, time.UTC)
	for _, c := range []struct {
		from, to string
		at       time.Duration
		ok       bool
	}{
		{ConsultationScheduled, ConsultationInProgress, -10 * time.Minute, true},
		{ConsultationScheduled, ConsultationInProgress, -11 * time.Minute, false},
		{ConsultationScheduled, ConsultationNoShow, -time.Minute, false},
		{ConsultationScheduled, ConsultationNoShow, 0, true},
		{ConsultationScheduled, ConsultationCompleted, time.Minute, true},
		{ConsultationInProgress, ConsultationCompleted, 24 * time.Hour, true},
		{ConsultationInProgress, ConsultationNoShow, time.Minute, true},
		{ConsultationInProgress, ConsultationInProgress, time.Minute, true},
		{ConsultationInProgress, ConsultationScheduled, time.Minute, false},
		{ConsultationScheduled, ConsultationCancelled, time.Minute, false},
		{ConsultationCompleted, ConsultationNoShow, time.Minute, false},
		{ConsultationNoShow, ConsultationInProgress, time.Minute, false},
		{ConsultationCancelled, ConsultationCompleted, time.Minute, false},
	} {
		x := Teleconsultation{ScheduledAt: start, Status: c.from}
		err := x.Apply(TeleconsultationChange{Status: &c.to}, start.Add(c.at))
		if (err == nil) != c.ok || (c.ok && x.Status != c.to) || (!c.ok && x.Status != c.from) {
			t.Errorf("%s to %s at %v: %v, now %s", c.from, c.to, c.at, err, x.Status)
		}
	}

	notes, blank := " Rever em 3 meses. ", " "
	x := Teleconsultation{ScheduledAt: start, Status: ConsultationCompleted}
	if err := x.Apply(TeleconsultationChange{SetNotes: true, Notes: &notes}, start); err != nil || *x.ClinicalNotes != "Rever em 3 meses." {
		t.Fatalf("notes of a completed consultation: %v %v", err, x.ClinicalNotes)
	}
	if err := x.Apply(TeleconsultationChange{SetNotes: true, Notes: &blank}, start); err != nil || x.ClinicalNotes != nil {
		t.Fatalf("blank notes clear them: %v %v", err, x.ClinicalNotes)
	}

	var state *StateError
	x = Teleconsultation{ScheduledAt: start, Status: ConsultationScheduled}
	if err := x.Cancel(start); !errors.As(err, &state) {
		t.Fatalf("cancelled after the start: %v", err)
	}
	if err := x.Cancel(start.Add(-time.Second)); err != nil || x.Status != ConsultationCancelled {
		t.Fatalf("cancel: %v", err)
	}
	if err := x.Cancel(start.Add(-time.Second)); !errors.As(err, &state) {
		t.Fatalf("cancelled twice: %v", err)
	}
}
