package domain

import (
	"strings"
	"testing"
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
