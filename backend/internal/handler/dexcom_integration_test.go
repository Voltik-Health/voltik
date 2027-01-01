package handler_test

import (
	"bytes"
	"context"
	"fmt"
	"io"
	"log/slog"
	"net/http/httptest"
	"net/url"
	"strings"
	"testing"
	"time"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/encryption"
	"github.com/voltik/voltik/backend/internal/integrations/dexcom"
	"github.com/voltik/voltik/backend/internal/integrations/dexcom/dexcomtest"
	"github.com/voltik/voltik/backend/internal/repository"
)

// Dexcom accounts (DVT-85): the whole API against a Dexcom with the rules of
// the real one.

func dexcomService(store *repository.Store, serverURL string, key byte) *dexcom.Service {
	box, err := encryption.NewBox(bytes.Repeat([]byte{key}, encryption.KeySize))
	if err != nil {
		panic(err)
	}
	client := dexcom.NewClient(serverURL, dexcomtest.ClientID, dexcomtest.ClientSecret, dexcomtest.RedirectURI)
	return dexcom.NewService(store, client, box, []byte(testSecret), quiet{}, quiet{}, slog.New(slog.NewTextHandler(io.Discard, nil)))
}

const connectPath, finishPath = "/v1/me/integrations/dexcom/connect", "/v1/me/integrations/dexcom"

func stateOf(c *client, query string) string {
	c.t.Helper()
	u, err := url.Parse(c.must(200, "GET", connectPath+query, "")["authorization_url"].(string))
	if err != nil {
		c.t.Fatal(err)
	}
	return u.Query().Get("state")
}

func finishBody(code, state string) string { return fmt.Sprintf(`{"code":%q,"state":%q}`, code, state) }

func connectDexcom(c *client, dex *dexcomtest.Server, query string) map[string]any {
	c.t.Helper()
	return c.must(200, "POST", finishPath, finishBody(dex.Approve(), stateOf(c, query)))
}

// syncNow runs the job as if the 15 minutes had passed.
func syncNow(t *testing.T, api testAPI) {
	t.Helper()
	dbtest.Exec(t, `UPDATE external_data_connections SET next_sync_at = now()`)
	api.dexcom.Sync(context.Background())
}

func stored(t *testing.T) int { return dbtest.Count(t, `SELECT count(*) FROM glucose_readings`) }

func TestDexcomAccount(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	now := time.Now().UTC().Truncate(time.Minute)
	dex.Add(now.Add(-40*24*time.Hour), now.Add(-3*time.Hour), 45) // critical, but hours late

	d := connectDexcom(rosa, dex, "")
	if d["brand_model"] != "Dexcom" || d["device_type"] != "cgm_sensor" || d["connection_status"] != "active" || d["connected_account"] != "dexcom" {
		t.Fatalf("sensor: %v", d)
	}
	syncNow(t, api)
	if n := stored(t); n != 30*24*12 {
		t.Fatalf("%d readings, want the last 30 days", n)
	}
	syncNow(t, api)
	if n := stored(t); n != 30*24*12 {
		t.Fatalf("%d readings after the second sync, want no copies", n)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM glucose_readings WHERE source = 'cgm_sensor' AND idempotency_key LIKE 'dexcom:%' AND device_id = $1`, id(d)); n != 30*24*12 {
		t.Fatalf("%d readings with the source, the key and the sensor", n)
	}
	if latest := rosa.must(200, "GET", "/v1/me/glucose-readings/latest", ""); latest["value_mg_dl"] != 45.0 || latest["trend"] != "stable" {
		t.Fatalf("latest: %v", latest)
	}
	// Hours late: no alert, now or from the monitor of silent sensors.
	dbtest.Exec(t, `UPDATE devices SET last_synced_at = now() - interval '1 hour'`)
	api.alerts.CheckSensors(context.Background())
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts`); n != 0 {
		t.Fatalf("%d alerts, want none", n)
	}

	// New readings, and one that the phone only sent to Dexcom now.
	dex.Add(now.Add(-2*time.Hour-50*time.Minute), now.Add(-2*time.Hour-40*time.Minute), 120)
	late := 99
	dex.AddReadings(dexcomtest.Reading{ID: "late", At: now.Add(-9*time.Hour - 2*time.Minute), Value: &late})
	syncNow(t, api)
	if n := stored(t); n != 30*24*12+4 {
		t.Fatalf("%d readings, want 4 more", n)
	}

	// The tokens cannot be read in the database.
	if n := dbtest.Count(t, `SELECT count(*) FROM external_data_connections
		WHERE position('access-'::bytea IN access_token) = 0 AND position('refresh-'::bytea IN refresh_token) = 0 AND length(access_token) > 50`); n != 1 {
		t.Fatal("the tokens are readable")
	}

	// Removing the sensor ends the connection. What was received stays.
	rosa.must(204, "DELETE", "/v1/me/devices/"+id(d), "")
	if n := dbtest.Count(t, `SELECT count(*) FROM external_data_connections WHERE access_token IS NULL AND refresh_token IS NULL AND deleted_at IS NOT NULL`); n != 1 {
		t.Fatal("the tokens must be gone")
	}
	before := dex.Calls("/v3/users/self/egvs")
	syncNow(t, api)
	if dex.Calls("/v3/users/self/egvs") != before || stored(t) != 30*24*12+4 {
		t.Fatal("a removed account must not be asked for anything, and its readings stay")
	}

	// Connected once more: a new sensor, and no copies of what was there.
	again := connectDexcom(rosa, dex, "")
	if id(again) == id(d) {
		t.Fatal("want a new sensor")
	}
	syncNow(t, api)
	if n := stored(t); n != 30*24*12+4 {
		t.Fatalf("%d readings after connecting again", n)
	}
	sensor := only(t, rosa.must(200, "GET", "/v1/me/devices", ""))
	if sensor["connected_account"] != "dexcom" || sensor["last_synced_at"] == nil || sensor["first_reading_at"] == nil {
		t.Fatalf("sensor: %v", sensor)
	}
}

func TestDexcomOnlyForWhoAsked(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")

	// A link that Manuel made never connects anything to Rosa.
	expectCode(t, rosa, 403, "link_expired", "POST", finishPath, finishBody(dex.Approve(), stateOf(manuel, "")))
	expectCode(t, rosa, 403, "link_expired", "POST", finishPath, finishBody(dex.Approve(), "invented"))
	if dex.Calls("/v3/oauth2/token") != 0 {
		t.Fatal("the code must not be used")
	}
	// A code Dexcom does not know, and one already used.
	expectCode(t, rosa, 403, "link_expired", "POST", finishPath, finishBody("invented", stateOf(rosa, "")))
	code, state := dex.Approve(), stateOf(rosa, "")
	rosa.must(200, "POST", finishPath, finishBody(code, state))
	expectCode(t, rosa, 403, "link_expired", "POST", finishPath, finishBody(code, state))
	expectCode(t, rosa, 400, "invalid_request", "POST", finishPath, `{`)
	if n := dbtest.Count(t, `SELECT count(*) FROM external_data_connections`); n != 1 {
		t.Fatalf("%d connections", n)
	}

	dex.SetDown(true)
	expectCode(t, manuel, 503, "service_unavailable", "POST", finishPath, finishBody("x", stateOf(manuel, "")))
	if n := dbtest.Count(t, `SELECT count(*) FROM devices`); n != 1 {
		t.Fatalf("%d sensors", n)
	}

	// Without a session, and for someone who is not a patient.
	nobody := &client{t: t, api: api}
	expectCode(t, nobody, 401, "unauthenticated", "GET", connectPath, "")
	expectCode(t, nobody, 401, "unauthenticated", "POST", finishPath, finishBody("x", "y"))
	ana, _ := signIn(t, api, "ana")
	expectCode(t, ana, 404, "patient_profile_not_found", "GET", connectPath, "")
	expectCode(t, ana, 404, "patient_profile_not_found", "POST", finishPath, finishBody("x", "y"))
}

func TestDexcomReplacesTheSensorInUse(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	old := id(rosa.must(201, "POST", "/v1/me/devices", `{"device_type":"cgm_sensor","brand_model":"FreeStyle Libre 3"}`))

	expectCode(t, rosa, 409, "active_sensor_exists", "GET", connectPath, "")
	d := connectDexcom(rosa, dex, "?replace=true")
	if n := dbtest.Count(t, `SELECT count(*) FROM devices WHERE id = $1 AND connection_status = 'replaced'`, old); n != 1 {
		t.Fatal("the old sensor must be replaced")
	}
	// The account already connected needs no permission to connect again, and keeps its sensor.
	if again := connectDexcom(rosa, dex, ""); id(again) != id(d) {
		t.Fatal("want the same sensor")
	}
	// A sensor fed by an account takes no uploads and no status from the phone.
	expectCode(t, rosa, 409, "invalid_state", "POST", "/v1/me/devices/"+id(d)+"/nightscout-secret", "")
	if s := rosa.must(200, "PATCH", "/v1/me/devices/"+id(d)+"/status", `{"connection_status":"disconnected"}`); s["connection_status"] != "active" {
		t.Fatalf("status: %v", s)
	}

	// Another sensor in its place ends the connection.
	rosa.must(201, "POST", "/v1/me/devices/"+id(d)+"/replace", `{"device_type":"cgm_sensor","brand_model":"FreeStyle Libre 3"}`)
	if n := dbtest.Count(t, `SELECT count(*) FROM external_data_connections WHERE deleted_at IS NULL OR refresh_token IS NOT NULL`); n != 0 {
		t.Fatal("the connection must end with its sensor")
	}

	// Another sensor appeared while the patient was at Dexcom.
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	state := stateOf(manuel, "")
	manuel.must(201, "POST", "/v1/me/devices", `{"device_type":"cgm_sensor","brand_model":"FreeStyle Libre 3"}`)
	expectCode(t, manuel, 409, "active_sensor_exists", "POST", finishPath, finishBody(dex.Approve(), state))
	if n := len(items(manuel.must(200, "GET", "/v1/me/devices", ""))); n != 1 {
		t.Fatalf("%d sensors", n)
	}
}

func TestDexcomTokens(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	now := time.Now().UTC().Truncate(time.Minute)
	dex.Add(now.Add(-4*time.Hour), now.Add(-3*time.Hour), 110)
	d := connectDexcom(rosa, dex, "")

	// About to expire, and refused before its time: a new one both times.
	dbtest.Exec(t, `UPDATE external_data_connections SET expires_at = now() + interval '1 minute'`)
	syncNow(t, api)
	dex.ExpireAccess()
	syncNow(t, api)
	if n := dex.Calls("/v3/oauth2/token"); n != 3 || stored(t) != 13 {
		t.Fatalf("%d token requests and %d readings", n, stored(t))
	}

	// Dexcom down is not the patient's problem.
	dex.SetDown(true)
	dbtest.Exec(t, `UPDATE external_data_connections SET expires_at = now()`)
	syncNow(t, api)
	dex.SetDown(false)
	// Nor is another key in the server: the tokens stay for when the right one is back.
	dbtest.Exec(t, `UPDATE external_data_connections SET next_sync_at = now()`)
	dexcomService(api.store, dex.URL, 2).Sync(context.Background())
	if n := dbtest.Count(t, `SELECT count(*) FROM external_data_connections WHERE refresh_token IS NOT NULL`); n != 1 {
		t.Fatal("the tokens must stay")
	}
	syncNow(t, api)
	if s := only(t, rosa.must(200, "GET", "/v1/me/devices", "")); s["connection_status"] != "active" {
		t.Fatalf("sensor: %v", s)
	}

	// The patient removes Voltik at Dexcom: one warning, and no more requests.
	dex.Revoke()
	syncNow(t, api)
	calls := dex.Calls("/v3/oauth2/token")
	syncNow(t, api)
	if dex.Calls("/v3/oauth2/token") != calls {
		t.Fatal("must not ask again")
	}
	if s := only(t, rosa.must(200, "GET", "/v1/me/devices", "")); s["connection_status"] != "disconnected" || s["connected_account"] != "dexcom" {
		t.Fatalf("sensor: %v", s)
	}
	a := only(t, rosa.must(200, "GET", "/v1/me/alerts", ""))
	if a["alert_type"] != "sensor_disconnected" || a["device_id"] != id(d) || !strings.Contains(a["message"].(string), "Dexcom") || a["ack_status"] != "pending" {
		t.Fatalf("alert: %v", a)
	}
	// The monitor of silent sensors adds nothing of its own, much less about Bluetooth.
	dbtest.Exec(t, `UPDATE alerts SET ack_status = 'acknowledged', acknowledged_at = GREATEST(now(), triggered_at), triggered_at = now() - interval '2 hours'`)
	dbtest.Exec(t, `UPDATE devices SET last_synced_at = now() - interval '1 hour'`)
	api.alerts.CheckSensors(context.Background())
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts`); n != 1 {
		t.Fatalf("%d alerts", n)
	}

	// Connected again: the same sensor, active, with what it had missed.
	dbtest.Exec(t, `UPDATE alerts SET ack_status = 'pending', acknowledged_at = NULL`)
	dex.Add(now.Add(-2*time.Hour-55*time.Minute), now.Add(-2*time.Hour-55*time.Minute), 130)
	if again := connectDexcom(rosa, dex, ""); id(again) != id(d) || again["connection_status"] != "active" {
		t.Fatalf("sensor: %v", again)
	}
	if a := only(t, rosa.must(200, "GET", "/v1/me/alerts", "")); a["ack_status"] != "resolved" {
		t.Fatalf("alert: %v", a)
	}
	syncNow(t, api)
	if stored(t) != 14 {
		t.Fatalf("%d readings", stored(t))
	}
}

// What the patient does while a sync runs always wins.
func TestDexcomRaces(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	now := time.Now().UTC().Truncate(time.Minute)
	dex.Add(now.Add(-4*time.Hour), now.Add(-3*time.Hour), 110)
	d := connectDexcom(rosa, dex, "")
	during := func(path string, do func()) {
		t.Helper()
		done := false
		dex.Hook(func(p string) {
			if p == path && !done {
				done = true
				do()
			}
		})
		syncNow(t, api)
		dex.Hook(nil)
		if !done {
			t.Fatalf("%s was not asked", path)
		}
	}

	// Connected again while the old tokens are being refused: no warning, and the new ones stay.
	dbtest.Exec(t, `UPDATE external_data_connections SET expires_at = now()`)
	dex.Revoke()
	code, state := dex.Approve(), stateOf(rosa, "")
	during("/v3/oauth2/token", func() { rosa.must(200, "POST", finishPath, finishBody(code, state)) })
	if n := dbtest.Count(t, `SELECT count(*) FROM alerts`); n != 0 {
		t.Fatalf("%d alerts", n)
	}
	syncNow(t, api)
	if stored(t) != 13 {
		t.Fatalf("%d readings", stored(t))
	}

	// Removed while new tokens arrive, and while readings arrive: nothing comes back to life.
	dbtest.Exec(t, `UPDATE external_data_connections SET expires_at = now()`)
	during("/v3/oauth2/token", func() { rosa.must(204, "DELETE", "/v1/me/devices/"+id(d), "") })
	d = connectDexcom(rosa, dex, "")
	dbtest.Exec(t, `DELETE FROM glucose_readings`)
	during("/v3/users/self/egvs", func() { rosa.must(204, "DELETE", "/v1/me/devices/"+id(d), "") })
	if n := dbtest.Count(t, `SELECT count(*) FROM external_data_connections WHERE refresh_token IS NOT NULL OR deleted_at IS NULL`); n != 0 || stored(t) != 0 {
		t.Fatalf("%d connections and %d readings", n, stored(t))
	}

	// Many at once: one sensor and one connection.
	bodies := make(chan string, 8)
	for range 8 {
		bodies <- finishBody(dex.Approve(), stateOf(rosa, ""))
	}
	for _, status := range atOnce(8, func() int { s, _ := rosa.call("POST", finishPath, <-bodies); return s }) {
		if status != 200 {
			t.Fatalf("status %d", status)
		}
	}
	only(t, rosa.must(200, "GET", "/v1/me/devices", ""))

	// Two instances at the same time ask each account once.
	before := dex.Calls("/v3/users/self/egvs")
	dbtest.Exec(t, `UPDATE external_data_connections SET next_sync_at = now()`)
	atOnce(4, func() int { api.dexcom.Sync(context.Background()); return 0 })
	if n := dex.Calls("/v3/users/self/egvs") - before; n != 1 {
		t.Fatalf("asked %d times", n)
	}
}

// Another source already gave some of the same moments, and a meal waited for its readings.
func TestDexcomFillsWhatIsMissing(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	now := time.Now().UTC().Truncate(time.Minute)
	start := now.Add(-7 * time.Hour)
	old := id(rosa.must(201, "POST", "/v1/me/devices", `{"device_type":"cgm_sensor","brand_model":"FreeStyle Libre 3"}`))
	rosa.must(200, "POST", "/v1/me/glucose-readings/batch", `{"readings":[`+readingJSON("phone-1", start.Add(time.Minute), 100, old)+`]}`)

	pid := patientID(rosa)
	dbtest.Exec(t, `INSERT INTO meals (patient_id, meal_type_id, meal_date, status, eaten_at, postprandial_computed_at)
		SELECT $1, (SELECT min(id) FROM meal_types), current_date, 'eaten', v.at, now() FROM (VALUES ($2::timestamptz), ($3::timestamptz)) AS v (at)`,
		pid, start.Add(30*time.Minute), now.Add(-4*time.Hour))
	dex.Add(start, start.Add(30*time.Minute), 100)
	dex.Add(start.Add(35*time.Minute), now.Add(-3*time.Hour), 160)
	connectDexcom(rosa, dex, "?replace=true")
	syncNow(t, api)
	if n := stored(t); n != 4*12+1 { // 49 of Dexcom, less the one the phone had, plus the phone's
		t.Fatalf("%d readings", n)
	}
	api.diary.ComputeImpacts(context.Background())
	if n := dbtest.Count(t, `SELECT count(*) FROM meals WHERE postprandial_delta_mg_dl = 60`); n != 1 {
		t.Fatal("the meal with all its readings must have its impact")
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM meals WHERE postprandial_delta_mg_dl IS NULL`); n != 1 {
		t.Fatal("the meal still waiting for readings has none")
	}
}

func TestDexcomAndTheAccount(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	connectDexcom(rosa, dex, "") // an account without any reading
	syncNow(t, api)
	if n := dbtest.Count(t, `SELECT count(*) FROM external_data_connections WHERE last_synced_at IS NOT NULL`); n != 1 {
		t.Fatal("an empty account is a sync that worked")
	}
	dbtest.Exec(t, `UPDATE users SET account_status = 'suspended'`)
	before := dex.Calls("/v3/users/self/dataRange")
	syncNow(t, api)
	if dex.Calls("/v3/users/self/dataRange") != before {
		t.Fatal("a suspended account must not be synced")
	}
	dbtest.Exec(t, `UPDATE users SET account_status = 'active'`)
	rosa.must(204, "DELETE", "/v1/me", "")
	if n := dbtest.Count(t, `SELECT count(*) FROM external_data_connections WHERE refresh_token IS NOT NULL OR deleted_at IS NULL`); n != 0 {
		t.Fatal("the tokens must go when the patient deletes the account")
	}
}

func TestDexcomCallback(t *testing.T) {
	api := newFullAPI(t)
	get := func(query string) (int, string) {
		rec := httptest.NewRecorder()
		api.ServeHTTP(rec, httptest.NewRequest("GET", "/v1/integrations/dexcom/callback"+query, nil))
		if rec.Code == 302 && (rec.Header().Get("Cache-Control") != "no-store" || rec.Header().Get("Referrer-Policy") != "no-referrer") {
			t.Errorf("headers: %v", rec.Header())
		}
		return rec.Code, rec.Header().Get("Location")
	}
	for query, want := range map[string]string{
		"?code=a%26b&state=s":              "voltik-staging://dexcom?code=a%26b&state=s",
		"?error=access_denied&state=s":     "voltik-staging://dexcom?error=access_denied&state=s",
		"?code=a&next=https%3A%2F%2Fevil/": "voltik-staging://dexcom?code=a",
		"?code=a%0d%0aSet-Cookie%3A+x%3Dy": "voltik-staging://dexcom?code=a%0D%0ASet-Cookie%3A+x%3Dy",
	} {
		if status, location := get(query); status != 302 || location != want {
			t.Errorf("%s: %d %s", query, status, location)
		}
	}
	if status, _ := get("?state=s"); status != 400 {
		t.Errorf("without code or error: %d", status)
	}
}
