package encryption

import (
	"bytes"
	"encoding/base64"
	"encoding/hex"
	"strings"
	"testing"
)

func box(t *testing.T, fill byte) *Box {
	t.Helper()
	b, err := NewBox(bytes.Repeat([]byte{fill}, KeySize))
	if err != nil {
		t.Fatal(err)
	}
	return b
}

func TestSealAndOpen(t *testing.T) {
	b := box(t, 1)
	sealed := b.Seal("the token", "patient 1")
	if bytes.Contains(sealed, []byte("token")) {
		t.Fatal("the text is readable")
	}
	if bytes.Equal(sealed, b.Seal("the token", "patient 1")) {
		t.Fatal("the same text must never look the same twice")
	}
	if text, err := b.Open(sealed, "patient 1"); err != nil || text != "the token" {
		t.Fatalf("Open = %q, %v", text, err)
	}

	changed := bytes.Clone(sealed)
	changed[len(changed)-1] ^= 1
	for name, open := range map[string]func() (string, error){
		"another patient": func() (string, error) { return b.Open(sealed, "patient 2") },
		"another key":     func() (string, error) { return box(t, 2).Open(sealed, "patient 1") },
		"changed":         func() (string, error) { return b.Open(changed, "patient 1") },
		"cut short":       func() (string, error) { return b.Open(sealed[:5], "patient 1") },
		"empty":           func() (string, error) { return b.Open(nil, "patient 1") },
	} {
		if text, err := open(); err != ErrOpen || text != "" {
			t.Errorf("%s: Open = %q, %v", name, text, err)
		}
	}
}

func TestParseKey(t *testing.T) {
	key := bytes.Repeat([]byte{0xa7}, KeySize)
	for _, s := range []string{hex.EncodeToString(key), " " + base64.StdEncoding.EncodeToString(key) + "\n"} {
		if got, err := ParseKey(s); err != nil || !bytes.Equal(got, key) {
			t.Errorf("ParseKey(%q) = %x, %v", s, got, err)
		}
	}
	for _, s := range []string{"", "short", strings.Repeat("a", 32), hex.EncodeToString(key[:16]), strings.Repeat("z", 64)} {
		if _, err := ParseKey(s); err != ErrKey {
			t.Errorf("ParseKey(%q) = %v, want ErrKey", s, err)
		}
	}
	if _, err := NewBox(key[:16]); err != ErrKey {
		t.Errorf("NewBox with a short key = %v", err)
	}
}
