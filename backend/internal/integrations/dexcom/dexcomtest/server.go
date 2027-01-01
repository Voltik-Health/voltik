// Package dexcomtest is a Dexcom API for the tests, with the rules of the real
// one (https://developer.dexcom.com): single-use codes and refresh tokens,
// ranges of at most 30 days, UTC times.
package dexcomtest

import (
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"net/url"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"
)

const (
	ClientID     = "voltik-test"
	ClientSecret = "voltik-test-secret"
	RedirectURI  = "https://voltik.test/v1/integrations/dexcom/callback"
)

// Reading is one the account has. A nil value is a record without glucose.
type Reading struct {
	ID     string
	At     time.Time
	Value  *int
	Status string
	Trend  string
}

// Server is a Dexcom with one account.
type Server struct {
	*httptest.Server
	t testing.TB

	mu       sync.Mutex
	readings []Reading
	codes    map[string]bool
	refresh  map[string]bool // the ones that still work
	access   map[string]bool
	down     bool
	calls    map[string]int
	hook     func(path string) // runs before each answer, outside the lock
}

func New(t testing.TB) *Server {
	s := &Server{t: t, codes: map[string]bool{}, refresh: map[string]bool{}, access: map[string]bool{}, calls: map[string]int{}}
	mux := http.NewServeMux()
	mux.HandleFunc("POST /v3/oauth2/token", s.token)
	mux.HandleFunc("GET /v3/users/self/dataRange", s.authorized(s.dataRange))
	mux.HandleFunc("GET /v3/users/self/egvs", s.authorized(s.egvs))
	s.Server = httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		s.mu.Lock()
		s.calls[r.URL.Path]++
		down, hook := s.down, s.hook
		s.mu.Unlock()
		if hook != nil {
			hook(r.URL.Path)
		}
		if down {
			http.Error(w, "down", http.StatusServiceUnavailable)
			return
		}
		mux.ServeHTTP(w, r)
	}))
	t.Cleanup(s.Close)
	return s
}

// Add gives the account one reading every 5 minutes from start to end, all with the value.
func (s *Server) Add(start, end time.Time, value int) {
	s.mu.Lock()
	defer s.mu.Unlock()
	for at := start; !at.After(end); at = at.Add(5 * time.Minute) {
		s.readings = append(s.readings, Reading{ID: uuid.NewString(), At: at, Value: &value, Status: "ok", Trend: "flat"})
	}
}

func (s *Server) AddReadings(r ...Reading) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.readings = append(s.readings, r...)
}

// Approve is the patient who signs in and allows the app: it gives the code of the callback.
func (s *Server) Approve() string {
	s.mu.Lock()
	defer s.mu.Unlock()
	code := uuid.NewString()
	s.codes[code] = true
	return code
}

// Revoke is the patient who removes the app on the Dexcom site.
func (s *Server) Revoke() {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.refresh, s.access = map[string]bool{}, map[string]bool{}
}

// ExpireAccess makes the access tokens stop working before their time.
func (s *Server) ExpireAccess() {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.access = map[string]bool{}
}

func (s *Server) SetDown(down bool) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.down = down
}

// Hook runs f before each answer, with the path asked.
func (s *Server) Hook(f func(path string)) {
	s.mu.Lock()
	defer s.mu.Unlock()
	s.hook = f
}

// Calls says how many times a path was asked.
func (s *Server) Calls(path string) int {
	s.mu.Lock()
	defer s.mu.Unlock()
	return s.calls[path]
}

func answer(w http.ResponseWriter, status int, body any) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(body)
}

func (s *Server) token(w http.ResponseWriter, r *http.Request) {
	s.mu.Lock()
	defer s.mu.Unlock()
	if r.PostFormValue("client_id") != ClientID || r.PostFormValue("client_secret") != ClientSecret {
		answer(w, http.StatusUnauthorized, map[string]string{"error": "unauthorized_client"})
		return
	}
	valid := false
	switch r.PostFormValue("grant_type") {
	case "authorization_code":
		code := r.PostFormValue("code")
		valid = s.codes[code] && r.PostFormValue("redirect_uri") == RedirectURI
		delete(s.codes, code)
	case "refresh_token":
		token := r.PostFormValue("refresh_token")
		valid = s.refresh[token]
		delete(s.refresh, token)
	}
	if !valid {
		answer(w, http.StatusBadRequest, map[string]string{"error": "invalid_grant"})
		return
	}
	access, refresh := "access-"+uuid.NewString(), "refresh-"+uuid.NewString()
	s.access[access], s.refresh[refresh] = true, true
	answer(w, http.StatusOK, map[string]any{"access_token": access, "refresh_token": refresh, "expires_in": 7200, "token_type": "Bearer"})
}

func (s *Server) authorized(next func(url.Values) (int, any)) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		s.mu.Lock()
		defer s.mu.Unlock()
		token := r.Header.Get("Authorization")
		if len(token) < 8 || !s.access[token[len("Bearer "):]] {
			answer(w, http.StatusUnauthorized, map[string]any{"fault": map[string]string{"faultstring": "Invalid Access Token"}})
			return
		}
		status, body := next(r.URL.Query())
		answer(w, status, body)
	}
}

// The real one answers this without the "Z".
const noZone = "2006-01-02T15:04:05.000"

func (s *Server) dataRange(url.Values) (int, any) {
	if len(s.readings) == 0 {
		return http.StatusOK, map[string]any{"recordType": "dataRange", "egvs": nil, "calibrations": nil, "events": nil}
	}
	first, last := s.readings[0].At, s.readings[0].At
	for _, r := range s.readings {
		if r.At.Before(first) {
			first = r.At
		}
		if r.At.After(last) {
			last = r.At
		}
	}
	moment := func(t time.Time) map[string]string {
		return map[string]string{"systemTime": t.UTC().Format(noZone), "displayTime": t.UTC().Format(noZone)}
	}
	return http.StatusOK, map[string]any{"recordType": "dataRange", "egvs": map[string]any{"start": moment(first), "end": moment(last)}}
}

func (s *Server) egvs(q url.Values) (int, any) {
	from, err1 := time.Parse("2006-01-02T15:04:05", q.Get("startDate"))
	to, err2 := time.Parse("2006-01-02T15:04:05", q.Get("endDate"))
	if err1 != nil || err2 != nil || !from.Before(to) || to.Sub(from) > 30*24*time.Hour {
		s.t.Errorf("Dexcom refuses the range %q to %q", q.Get("startDate"), q.Get("endDate"))
		return http.StatusBadRequest, map[string]any{"message": fmt.Sprint("Validation error: ", err1, err2)}
	}
	records := []map[string]any{}
	for i := len(s.readings) - 1; i >= 0; i-- { // newest first
		r := s.readings[i]
		if r.At.Before(from) || !r.At.Before(to) {
			continue
		}
		rec := map[string]any{"recordId": r.ID, "systemTime": r.At.UTC().Format(time.RFC3339), "displayTime": r.At.Format(time.RFC3339),
			"value": r.Value, "status": nil, "trend": nil, "trendRate": nil, "unit": "mg/dL", "rateUnit": "mg/dL/min", "transmitterGeneration": "g7"}
		if r.Status != "" {
			rec["status"] = r.Status
		}
		if r.Trend != "" {
			rec["trend"] = r.Trend
		}
		records = append(records, rec)
	}
	return http.StatusOK, map[string]any{"recordType": "egv", "recordVersion": "3.0", "userId": "u", "records": records}
}
