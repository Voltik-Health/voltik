package handler_test

import (
	"bytes"
	"context"
	"errors"
	"fmt"
	"io"
	"log/slog"
	"net/http/httptest"
	"net/url"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/encryption"
	"github.com/voltik/voltik/backend/internal/integrations/dexcom"
	"github.com/voltik/voltik/backend/internal/integrations/dexcom/dexcomtest"
)

// Dexcom accounts (DVT-85): the whole API against a Dexcom with the rules of
// the real one.

func dexcomService(store dexcom.Store, serverURL string, key byte) *dexcom.Service {
	box, err := encryption.NewBox(bytes.Repeat([]byte{key}, encryption.KeySize))
	if err != nil {
		panic(err)
	}
	client := dexcom.NewClient(serverURL, dexcomtest.ClientID, dexcomtest.ClientSecret, dexcomtest.RedirectURI)
	return dexcom.NewService(store, client, box, []byte(testSecret), quiet{}, quiet{}, slog.New(slog.NewTextHandler(io.Discard, nil)))
}

const dexcomKey = 1 // what fills the key of the tests

const connectPath, finishPath = "/v1/me/integrations/dexcom/connect", "/v1/me/integrations/dexcom"

func stateOf(c *client, query string) string {
	c.t.Helper()
	u, err := url.Parse(c.must(200, "GET", connectPath+query, "")["authorization_url"].(string))
	if err != nil {
		c.t.Fatal(err)
	}
	return u.Query().Get("state")
}

// finishBody is what the app sends, with the code as the callback gives it.
func finishBody(code, state string) string {
	sealed, err := dexcomService(nil, "", dexcomKey).Seal(code, state)
	if err != nil {
		panic(err)
	}
	return fmt.Sprintf(`{"code":%q,"state":%q}`, sealed, state)
}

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
	dbtest.Exec(t, `UPDATE external_data_connections SET expires_at = now() WHERE deleted_at IS NULL`)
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
	dbtest.Exec(t, `UPDATE external_data_connections SET expires_at = now() WHERE deleted_at IS NULL`)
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
	dbtest.Exec(t, `UPDATE external_data_connections SET expires_at = now() WHERE deleted_at IS NULL`)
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

// The readings come a few at a time, and the two hours of a meal may end between two syncs.
func TestDexcomMealsBetweenSyncs(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	start := time.Now().UTC().Truncate(time.Minute).Add(-7 * time.Hour)
	// Eaten 2 minutes after a reading: the two hours end between the 13th and the 14th reading after it.
	dbtest.Exec(t, `INSERT INTO meals (patient_id, meal_type_id, meal_date, status, eaten_at, postprandial_computed_at)
		VALUES ($1, (SELECT min(id) FROM meal_types), current_date, 'eaten', $2, now())`, patientID(rosa), start.Add(32*time.Minute))
	connectDexcom(rosa, dex, "")
	dex.Add(start, start.Add(30*time.Minute), 100)
	dex.Add(start.Add(35*time.Minute), start.Add(150*time.Minute), 160)
	syncNow(t, api)
	api.diary.ComputeImpacts(context.Background())
	if n := dbtest.Count(t, `SELECT count(*) FROM meals WHERE postprandial_delta_mg_dl IS NULL`); n != 1 {
		t.Fatal("not with only a part of the two hours")
	}
	dex.Add(start.Add(155*time.Minute), start.Add(165*time.Minute), 150)
	syncNow(t, api)
	api.diary.ComputeImpacts(context.Background())
	if n := dbtest.Count(t, `SELECT count(*) FROM meals WHERE postprandial_delta_mg_dl = 60`); n != 1 {
		t.Fatal("the meal must have its impact")
	}
	// A reading from the middle of the two hours, which the phone sent later.
	dex.Add(start.Add(61*time.Minute), start.Add(61*time.Minute), 190)
	syncNow(t, api)
	api.diary.ComputeImpacts(context.Background())
	if n := dbtest.Count(t, `SELECT count(*) FROM meals WHERE postprandial_delta_mg_dl = 90`); n != 1 {
		t.Fatal("the late reading counts too")
	}
}

// Nobody refused the account, but nothing comes any more: another key, a registration that ended.
func TestDexcomSilentAccount(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	connectDexcom(rosa, dex, "")
	syncNow(t, api)
	status := func() any { return only(t, rosa.must(200, "GET", "/v1/me/devices", ""))["connection_status"] }
	dbtest.Exec(t, `UPDATE external_data_connections SET last_synced_at = now() - interval '23 hours'`)
	api.alerts.CheckSensors(context.Background())
	if status() != "active" {
		t.Fatal("a few hours without an answer are not the patient's problem")
	}
	dbtest.Exec(t, `UPDATE external_data_connections SET last_synced_at = now() - interval '25 hours'`)
	api.alerts.CheckSensors(context.Background())
	api.alerts.CheckSensors(context.Background())
	if a := only(t, rosa.must(200, "GET", "/v1/me/alerts", "")); status() != "disconnected" || !strings.Contains(a["message"].(string), "Dexcom") {
		t.Fatalf("one alert about the account: %v", a)
	}
	// It answers again, even without anything new.
	syncNow(t, api)
	if a := only(t, rosa.must(200, "GET", "/v1/me/alerts", "")); status() != "active" || a["ack_status"] != "resolved" {
		t.Fatalf("alert: %v", a)
	}
}

// failingStore loses the first tokens it is given.
type failingStore struct {
	dexcom.Store
	failed bool
}

func (s *failingStore) RenewTokens(ctx context.Context, id uuid.UUID, old, renewed domain.SealedTokens) (bool, error) {
	if !s.failed {
		s.failed = true
		return false, errors.New("the database is restarting")
	}
	return s.Store.RenewTokens(ctx, id, old, renewed)
}

func TestDexcomSavesTheNewTokensAgain(t *testing.T) {
	api := newFullAPI(t)
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	connectDexcom(rosa, api.dexcomServer, "")
	dbtest.Exec(t, `UPDATE external_data_connections SET expires_at = now() WHERE deleted_at IS NULL`)
	store := &failingStore{Store: api.store}
	dexcomService(store, api.dexcomServer.URL, dexcomKey).Sync(context.Background())
	if n := dbtest.Count(t, `SELECT count(*) FROM external_data_connections WHERE last_synced_at IS NOT NULL AND expires_at > now()`); n != 1 || !store.failed {
		t.Fatal("the new tokens must be saved in the second try")
	}
}

// A stopped account is only back when Dexcom answers again, and its warning
// ends with the sensor.
func TestDexcomStoppedAccount(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	now := time.Now().UTC().Truncate(time.Minute)
	pending := func() int {
		return len(items(rosa.must(200, "GET", "/v1/me/alerts?alert_type=sensor_disconnected&ack_status=pending", "")))
	}
	stop := func() map[string]any {
		t.Helper()
		d := connectDexcom(rosa, dex, "")
		syncNow(t, api)
		dex.Revoke()
		dbtest.Exec(t, `UPDATE external_data_connections SET expires_at = now() WHERE deleted_at IS NULL`)
		syncNow(t, api)
		if pending() != 1 {
			t.Fatalf("%d warnings", pending())
		}
		return d
	}

	// Neither a reading nor a report from a phone brings the account back.
	d := stop()
	before := only(t, rosa.must(200, "GET", "/v1/me/devices", ""))["last_synced_at"]
	rosa.must(200, "PATCH", "/v1/me/devices/"+id(d)+"/status", fmt.Sprintf(`{"last_reading_at":%q}`, now.Format(time.RFC3339)))
	if s := only(t, rosa.must(200, "GET", "/v1/me/devices", "")); s["last_synced_at"] != before {
		t.Fatalf("sensor: %v", s)
	}
	rosa.must(200, "POST", "/v1/me/glucose-readings/batch", fmt.Sprintf(
		`{"readings":[{"idempotency_key":"old","device_id":%q,"measured_at":%q,"value_mg_dl":120,"source":"cgm_sensor"}]}`, id(d), now.Format(time.RFC3339)))
	if s := only(t, rosa.must(200, "GET", "/v1/me/devices", "")); s["connection_status"] != "disconnected" || pending() != 1 {
		t.Fatalf("sensor: %v, %d warnings", s, pending())
	}

	rosa.must(204, "DELETE", "/v1/me/devices/"+id(d), "")
	if pending() != 0 {
		t.Fatal("the sensor is gone, and so is its warning")
	}
	d = stop()
	rosa.must(201, "POST", "/v1/me/devices/"+id(d)+"/replace", `{"device_type":"cgm_sensor","brand_model":"Libre"}`)
	if pending() != 0 {
		t.Fatal("the sensor was replaced")
	}
}

// Who follows the patient knows it too, also without permission for the values.
func TestDexcomSeenByTheFamily(t *testing.T) {
	api := newFullAPI(t)
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	ines, inesID := signIn(t, api, "ines")
	dbtest.Exec(t, `INSERT INTO caregiver_links (patient_id, caregiver_user_id, permission_level, status, linked_at)
		VALUES ($1, $2, 'alerts_only', 'active', now())`, patientID(rosa), inesID)
	account := func() any { return only(t, ines.must(200, "GET", "/v1/caregiving/patients", ""))["connected_account"] }
	if account() != nil {
		t.Fatal("no account yet")
	}
	d := connectDexcom(rosa, api.dexcomServer, "")
	if account() != "dexcom" {
		t.Fatal("the family must know")
	}
	rosa.must(204, "DELETE", "/v1/me/devices/"+id(d), "")
	if account() != nil {
		t.Fatal("the account ended")
	}
}

// What the phone sends from Health Connect may be what Dexcom already gave.
func TestDexcomAndHealthConnect(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	at := time.Now().UTC().Truncate(time.Minute).Add(-4 * time.Hour)
	dex.Add(at, at, 110)
	connectDexcom(rosa, dex, "")
	syncNow(t, api)
	reading := func(key string, at time.Time) string {
		return fmt.Sprintf(`{"idempotency_key":%q,"measured_at":%q,"value_mg_dl":111,"source":"health_connect_sync"}`, key, at.Format(time.RFC3339))
	}
	rosa.must(200, "POST", "/v1/me/glucose-readings/batch", `{"readings":[`+reading("hc-1", at.Add(time.Minute))+`,`+reading("hc-2", at.Add(time.Hour))+`]}`)
	if stored(t) != 2 {
		t.Fatalf("%d readings", stored(t))
	}
}

// Readings of weeks ago may reach Dexcom after newer ones: once a day the whole month is asked for.
func TestDexcomLateReadings(t *testing.T) {
	api := newFullAPI(t)
	dex := api.dexcomServer
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	now := time.Now().UTC().Truncate(time.Minute)
	dex.Add(now.Add(-4*time.Hour), now.Add(-4*time.Hour), 110)
	dex.Add(now.Add(-20*24*time.Hour), now.Add(-20*24*time.Hour), 120)
	connectDexcom(rosa, dex, "")
	syncNow(t, api)
	dex.Add(now.Add(-3*24*time.Hour), now.Add(-3*24*time.Hour), 130)
	dbtest.Exec(t, `UPDATE external_data_connections SET last_synced_at = now() - interval '1 day'`)
	syncNow(t, api)
	if stored(t) != 3 {
		t.Fatalf("%d readings", stored(t))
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
		"?error=access_denied&state=s":      "voltik-staging://dexcom?error=access_denied&state=s",
		"?error=a&next=https%3A%2F%2Fevil/": "voltik-staging://dexcom?error=a",
		"?error=a%0d%0aSet-Cookie%3A+x%3Dy": "voltik-staging://dexcom?error=a%0D%0ASet-Cookie%3A+x%3Dy",
	} {
		if status, location := get(query); status != 302 || location != want {
			t.Errorf("%s: %d %s", query, status, location)
		}
	}

	// Another app may take the address that opens ours. The code in it works only for who asked for it.
	rosa, ana := signUpPatient(t, api, "rosa", "1955-07-19"), signUpPatient(t, api, "ana", "1970-01-02")
	hers, other := stateOf(rosa, ""), stateOf(ana, "")
	code := api.dexcomServer.Approve()
	_, location := get("?code=" + code + "&state=" + hers)
	u, err := url.Parse(location)
	if err != nil || u.Scheme != "voltik-staging" || u.Query().Get("state") != hers || strings.Contains(location, code) {
		t.Fatalf("%s: %v", location, err)
	}
	body := func(code, state string) string { return fmt.Sprintf(`{"code":%q,"state":%q}`, code, state) }
	ana.must(403, "POST", finishPath, body(u.Query().Get("code"), other))
	ana.must(403, "POST", finishPath, body(u.Query().Get("code"), hers))
	rosa.must(403, "POST", finishPath, body(code, hers)) // not one that came through the callback
	rosa.must(200, "POST", finishPath, body(u.Query().Get("code"), hers))

	if status, _ := get("?state=s"); status != 400 {
		t.Errorf("without code or error: %d", status)
	}
}
