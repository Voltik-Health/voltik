package domain

import (
	"strings"
	"testing"
	"time"
	"unicode/utf8"

	"github.com/google/uuid"
)

func TestEmergencyContactRules(t *testing.T) {
	c := EmergencyContact{FullName: "  Joana Sousa ", Relationship: ptrTo("  "), Phone: "+351 912-345.678"}
	c.Normalize()
	if c.FullName != "Joana Sousa" || c.Relationship != nil || c.Phone != "+351912345678" || c.Validate() != nil {
		t.Fatalf("normalized: %+v %v", c, c.Validate())
	}
	for _, phone := range []string{"912345678", "+0351912345678", "+351", "+3519123456789012", "+351 91x 345 678"} {
		bad := EmergencyContact{FullName: "Joana", Phone: phone}
		bad.Normalize()
		if bad.Validate() == nil {
			t.Errorf("%q must not be accepted", phone)
		}
	}

	before := EmergencyContact{Phone: "+351912345678", NotifyBySMS: true}
	for _, c := range []struct {
		after EmergencyContact
		want  bool
	}{
		{EmergencyContact{Phone: "+351912345678", NotifyBySMS: true}, false},
		{EmergencyContact{Phone: "+351912345679", NotifyBySMS: true}, true},
		{EmergencyContact{Phone: "+351912345679", NotifyBySMS: false}, false},
	} {
		if NeedsNotice(before, c.after) != c.want {
			t.Errorf("%+v: notice = %v", c.after, !c.want)
		}
	}
	if !NeedsNotice(EmergencyContact{Phone: "+351912345678"}, before) {
		t.Error("turning the texts on sends the notice")
	}

	a, b := uuid.New(), uuid.New()
	if CheckContactOrder([]uuid.UUID{a, b}) != nil || CheckContactOrder(nil) == nil || CheckContactOrder([]uuid.UUID{a, a}) == nil {
		t.Error("the order has each contact once")
	}
}

// The patient chooses the numbers: without a limit an account could send
// texts at will to anyone.
func TestNoticeAllowed(t *testing.T) {
	for _, c := range []struct {
		sent, toNumber int
		want           bool
	}{{0, 0, true}, {4, 0, true}, {5, 0, false}, {1, 1, false}} {
		if NoticeAllowed(c.sent, c.toNumber) != c.want {
			t.Errorf("after %d notices, %d to the number: allowed = %v", c.sent, c.toNumber, !c.want)
		}
	}
}

// The patient also chooses their name, and the texts carry it to strangers:
// it must not bring a link, a number or a control character.
func TestNamesInTexts(t *testing.T) {
	for name, want := range map[string]string{
		"Manuel Sousa":                        "Manuel Sousa",
		"  Maria-José  D'Almeida ":            "Maria-José D'Almeida",
		"Dr. João M. Reis":                    "Dr. João M. Reis",
		"Ganhe 100€ em www.premio.pt/abc":     "Ganhe em www premio pt abc",
		"https://bit.ly/x":                    "https bit ly x",
		"Ana\nVoltik: ligue +351 760 000 000": "Ana Voltik ligue",
		"premio。pt":                           "premio pt",
		"- . 123":                             "Alguém",
		strings.Repeat("Ana ", 40):            strings.TrimSpace(strings.Repeat("Ana ", 15)),
	} {
		if got := smsName(name); got != want {
			t.Errorf("smsName(%q) = %q, want %q", name, got, want)
		}
	}
	value := 48
	for _, text := range []string{
		ContactNoticeText("Ana www.premio.pt"),
		EscalationText("Ana www.premio.pt", AlertCriticalLow, &value, time.Now(), true),
		EscalationText("Ana www.premio.pt", AlertCriticalLow, &value, time.Now(), false),
	} {
		if strings.Contains(text, "premio.pt") || !strings.Contains(text, "Ana www premio pt") {
			t.Errorf("a link goes out in a text: %s", text)
		}
	}
}

func TestContactNoticeText(t *testing.T) {
	text := ContactNoticeText("Manuel Sousa")
	if !strings.Contains(text, "Manuel Sousa indicou este número") || strings.Contains(strings.ToLower(text), "glic") ||
		strings.Contains(strings.ToLower(text), "diabet") {
		t.Fatalf("the notice names the patient and says nothing about their health: %s", text)
	}
	if n := utf8.RuneCountInString(ContactNoticeText(strings.Repeat("Ã", 150))); n > 480 {
		t.Fatalf("a long name keeps the text within 480 characters, not %d", n)
	}
}
