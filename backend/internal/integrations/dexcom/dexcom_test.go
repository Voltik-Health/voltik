package dexcom

import (
	"context"
	"encoding/base64"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"net/url"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

func TestState(t *testing.T) {
	key, now := stateKey([]byte("0123456789abcdef0123456789abcdef")), time.Now().Truncate(time.Second)
	want := state{patient: uuid.New(), replace: true, expires: now.Add(stateLifetime)}
	text := want.encode(key)
	if got, ok := parseState(key, text, now); !ok || got != want {
		t.Fatalf("state = %+v %v, want %+v", got, ok, want)
	}
	if text == want.encode(key) {
		t.Fatal("two states must never be the same")
	}
	if got, ok := parseState(key, state{patient: want.patient, expires: want.expires}.encode(key), now); !ok || got.replace {
		t.Fatalf("state = %+v %v", got, ok)
	}

	raw, _ := base64.RawURLEncoding.DecodeString(text)
	other := uuid.New()
	copy(raw, other[:]) // the state of someone else, with a signature that is not for it
	for name, s := range map[string]string{
		"empty": "", "not base64": "%%%", "cut short": text[:40], "another patient": base64.RawURLEncoding.EncodeToString(raw),
		"another key": want.encode(stateKey([]byte("another secret"))),
	} {
		if _, ok := parseState(key, s, now); ok {
			t.Errorf("%s: accepted", name)
		}
	}
	if _, ok := parseState(key, text, now.Add(stateLifetime)); ok {
		t.Error("expired: accepted")
	}
}

func TestReadingFromRecord(t *testing.T) {
	device := uuid.New()
	for _, tc := range []struct {
		json  string
		value int // 0: left out
		trend string
	}{
		{`{"recordId":"a","systemTime":"2027-01-04T10:00:00Z","value":112,"status":"ok","trend":"fortyFiveUp"}`, 112, domain.TrendRising},
		{`{"recordId":"a","systemTime":"2027-01-04T10:00:00.000","value":112,"status":null,"trend":"doubleDown"}`, 112, domain.TrendFallingFast},
		{`{"recordId":"a","systemTime":"2027-01-04T11:00:00+01:00","value":39,"status":"low","trend":null}`, 39, domain.TrendUnknown},
		{`{"recordId":"a","systemTime":"2027-01-04T10:00:00Z","value":null,"status":"low","trend":"notComputable"}`, 39, domain.TrendUnknown},
		{`{"recordId":"a","systemTime":"2027-01-04T10:00:00Z","value":null,"status":"high","trend":"none"}`, 401, domain.TrendUnknown},
		{`{"recordId":"a","systemTime":"2027-01-04T10:00:00Z","value":null,"status":"unknown","trend":"somethingNew"}`, 0, ""},
		{`{"recordId":"a","systemTime":"2027-01-04T10:00:00Z","value":5.6,"unit":"mmol/L"}`, 101, domain.TrendUnknown},
		{`{"recordId":"a","systemTime":"2027-01-04T10:00:00Z","value":112,"unit":"mmol/L"}`, 112, domain.TrendUnknown},
		{`{"recordId":"","systemTime":"2027-01-04T10:00:00Z","value":112}`, 0, ""},
	} {
		var rec record
		if err := json.Unmarshal([]byte(tc.json), &rec); err != nil {
			t.Fatalf("%s: %v", tc.json, err)
		}
		r, ok := rec.reading(device)
		if ok != (tc.value != 0) {
			t.Errorf("%s: kept = %v", tc.json, ok)
			continue
		}
		if !ok {
			continue
		}
		if r.ValueMgDl != tc.value || r.Trend != tc.trend || r.IdempotencyKey != "dexcom:a" || r.Source != domain.SourceCGM ||
			*r.DeviceID != device || !r.MeasuredAt.Equal(time.Date(2027, 1, 4, 10, 0, 0, 0, time.UTC)) {
			t.Errorf("%s: %+v", tc.json, r)
		}
	}
}

func TestAuthorizeURL(t *testing.T) {
	u, err := url.Parse(NewClient(EU+"/", "id", "secret", "https://voltik.test/v1/integrations/dexcom/callback").authorizeURL("st"))
	if err != nil {
		t.Fatal(err)
	}
	q := u.Query()
	if u.Host != "api.dexcom.eu" || u.Path != "/v3/oauth2/login" || q.Get("client_id") != "id" || q.Get("response_type") != "code" ||
		q.Get("scope") != "offline_access" || q.Get("state") != "st" || q.Get("redirect_uri") != "https://voltik.test/v1/integrations/dexcom/callback" {
		t.Fatalf("address = %s", u)
	}
	if strings.Contains(u.String(), "secret") {
		t.Fatal("the client secret must never reach the browser")
	}
}

// What is not a clear "no" from Dexcom must never look like one: the patient would have to connect again.
func TestTokenErrors(t *testing.T) {
	var status int
	var body string
	srv := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, _ *http.Request) {
		w.Header().Set("Location", "https://elsewhere.test/")
		w.WriteHeader(status)
		_, _ = w.Write([]byte(body))
	}))
	defer srv.Close()
	c := NewClient(srv.URL, "id", "the-secret", "")
	for _, tc := range []struct {
		status int
		body   string
		grant  bool
	}{
		{400, `{"error":"invalid_grant"}`, true},
		{400, `{"error":"invalid_client"}`, false},
		{401, `{"error":"unauthorized_client"}`, false},
		{429, ``, false},
		{503, `<html>`, false},
		{302, ``, false},
		{200, `{"access_token":"a"}`, false},
		{200, `not json`, false},
	} {
		status, body = tc.status, tc.body
		_, err := c.refresh(context.Background(), "the-token")
		if err == nil || (err == errGrant) != tc.grant {
			t.Errorf("%d %s: %v", tc.status, tc.body, err)
		}
		if strings.Contains(err.Error(), "the-token") || strings.Contains(err.Error(), "the-secret") {
			t.Errorf("the error shows a secret: %v", err)
		}
	}
}
