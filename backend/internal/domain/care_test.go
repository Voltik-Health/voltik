package domain

import (
	"bytes"
	"strings"
	"testing"
)

func TestInviteCodes(t *testing.T) {
	// Every byte value maps to the alphabet, and the 256 values cover each
	// of the 32 characters the same number of times (no bias).
	all := make([]byte, 256)
	for i := range all {
		all[i] = byte(i)
	}
	seen := map[rune]int{}
	for i := 0; i < 256; i += InviteCodeLength {
		code, err := NewInviteCode(bytes.NewReader(all[i : i+InviteCodeLength]))
		if err != nil || !ValidInviteCode(code) {
			t.Fatalf("code %q is not valid: %v", code, err)
		}
		for _, r := range code {
			seen[r]++
		}
	}
	if len(seen) != len(InviteCodeAlphabet) {
		t.Fatalf("the codes use %d characters, want %d", len(seen), len(InviteCodeAlphabet))
	}
	for r, n := range seen {
		if n != 256/len(InviteCodeAlphabet) {
			t.Fatalf("%q appears %d times", r, n)
		}
	}
	for _, confusing := range "0O1I" {
		if strings.ContainsRune(InviteCodeAlphabet, confusing) {
			t.Fatalf("the alphabet has %q", confusing)
		}
	}
	if _, err := NewInviteCode(bytes.NewReader([]byte{1, 2})); err == nil {
		t.Fatal("a short random source is an error")
	}
}

func TestNormalizeCode(t *testing.T) {
	for in, want := range map[string]string{
		"k7mq2xrp":     "K7MQ2XRP",
		" K7MQ-2XRP ":  "K7MQ2XRP",
		"k7 mq 2x rp":  "K7MQ2XRP",
		"ATLANTICO-7F": "ATLANTICO7F",
	} {
		if got := NormalizeCode(in); got != want {
			t.Errorf("NormalizeCode(%q) = %q, want %q", in, got, want)
		}
	}
	for code, valid := range map[string]bool{"K7MQ2XRP": true, "K7MQ2XR": false, "K7MQ2XRP2": false, "K7MQ2XR0": false, "K7MQ2XRI": false} {
		if ValidInviteCode(code) != valid {
			t.Errorf("ValidInviteCode(%q) = %v", code, !valid)
		}
	}
}

func TestNewCareInviteValidate(t *testing.T) {
	level, bad, filha, blank := AccessAlertsOnly, "everything", "  Filha ", "   "
	cases := []struct {
		name   string
		invite NewCareInvite
		fields []string
	}{
		{"caregiver", NewCareInvite{Type: InviteCaregiver, PermissionLevel: &level, Relationship: &filha}, nil},
		{"caregiver without level", NewCareInvite{Type: InviteCaregiver}, []string{"permission_level"}},
		{"unknown level", NewCareInvite{Type: InviteCaregiver, PermissionLevel: &bad}, []string{"permission_level"}},
		{"clinician", NewCareInvite{Type: InviteProfessional}, nil},
		{"clinician with level", NewCareInvite{Type: InviteProfessional, PermissionLevel: &level, Relationship: &filha},
			[]string{"permission_level", "relationship"}},
		{"unknown type", NewCareInvite{Type: "friend"}, []string{"invite_type"}},
		{"blank relationship is dropped", NewCareInvite{Type: InviteCaregiver, PermissionLevel: &level, Relationship: &blank}, nil},
	}
	for _, c := range cases {
		c.invite.Normalize()
		err := c.invite.Validate()
		var fields []string
		if v, ok := err.(*ValidationError); ok {
			for _, i := range v.Issues {
				fields = append(fields, i.Field)
			}
		} else if err != nil {
			t.Fatalf("%s: %v", c.name, err)
		}
		if strings.Join(fields, ",") != strings.Join(c.fields, ",") {
			t.Errorf("%s: fields %v, want %v", c.name, fields, c.fields)
		}
	}
	n := NewCareInvite{Type: InviteCaregiver, PermissionLevel: &level, Relationship: &filha}
	n.Normalize()
	if *n.Relationship != "Filha" {
		t.Fatalf("the relationship is trimmed: %q", *n.Relationship)
	}
}
