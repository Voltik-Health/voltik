// Package dexcom connects a patient's Dexcom account and brings its readings
// (UC082), with the official Dexcom API v3 (https://developer.dexcom.com).
// Dexcom only gives readings about 3 hours after they were measured (1 hour in
// the US), so they complete the history and never raise an alert (ADR 0015).
package dexcom

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"math"
	"net/http"
	"net/url"
	"strings"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

// Servers of the Dexcom API. An account only works in the one of its region.
const (
	Sandbox = "https://sandbox-api.dexcom.com" // fictitious readings, for developers
	US      = "https://api.dexcom.com"
	EU      = "https://api.dexcom.eu" // everywhere else
	Japan   = "https://api.dexcom.jp"
)

const (
	maxWindow    = 30 * 24 * time.Hour // longest range of one request
	maxBodyBytes = 32 << 20            // 30 days are about 8,600 readings, 4 MB

	// A sensor does not measure below 40 or above 400 mg/dL: Dexcom says "low"
	// or "high", with these values in the API.
	lowValue, highValue = 39, 401
)

var (
	// errGrant: Dexcom no longer accepts the code or the refresh token. The patient has to sign in again.
	errGrant = errors.New("dexcom: the authorisation is not valid any more")
	// errUnauthorized: the access token is not accepted. A new one may be.
	errUnauthorized = errors.New("dexcom: access token refused")
)

// Client calls the Dexcom API as the app registered at developer.dexcom.com.
type Client struct {
	baseURL, clientID, clientSecret, redirectURI string
	http                                         *http.Client
}

func NewClient(baseURL, clientID, clientSecret, redirectURI string) *Client {
	return &Client{
		baseURL: strings.TrimRight(baseURL, "/"), clientID: clientID, clientSecret: clientSecret, redirectURI: redirectURI,
		http: &http.Client{
			Timeout: 30 * time.Second,
			// A redirect would take the tokens somewhere else.
			CheckRedirect: func(*http.Request, []*http.Request) error { return http.ErrUseLastResponse },
		},
	}
}

// authorizeURL is the Dexcom page where the patient signs in and allows Voltik.
func (c *Client) authorizeURL(state string) string {
	return c.baseURL + "/v3/oauth2/login?" + url.Values{
		"client_id": {c.clientID}, "redirect_uri": {c.redirectURI}, "response_type": {"code"},
		"scope": {"offline_access"}, "state": {state},
	}.Encode()
}

type tokens struct {
	Access    string `json:"access_token"`
	Refresh   string `json:"refresh_token"`
	ExpiresIn int    `json:"expires_in"` // seconds
}

func (c *Client) exchange(ctx context.Context, code string) (tokens, error) {
	return c.token(ctx, url.Values{"grant_type": {"authorization_code"}, "code": {code}, "redirect_uri": {c.redirectURI}})
}

// refresh gives new tokens. The refresh token works only once: the answer brings the next one.
func (c *Client) refresh(ctx context.Context, refreshToken string) (tokens, error) {
	return c.token(ctx, url.Values{"grant_type": {"refresh_token"}, "refresh_token": {refreshToken}})
}

func (c *Client) token(ctx context.Context, form url.Values) (tokens, error) {
	form.Set("client_id", c.clientID)
	form.Set("client_secret", c.clientSecret)
	req, err := http.NewRequestWithContext(ctx, http.MethodPost, c.baseURL+"/v3/oauth2/token", strings.NewReader(form.Encode()))
	if err != nil {
		return tokens{}, err
	}
	req.Header.Set("Content-Type", "application/x-www-form-urlencoded")
	status, body, err := c.do(req)
	if err != nil {
		return tokens{}, err
	}
	if status != http.StatusOK {
		var e struct {
			Error string `json:"error"`
		}
		_ = json.Unmarshal(body, &e)
		if status == http.StatusBadRequest && e.Error == "invalid_grant" {
			return tokens{}, errGrant
		}
		// Anything else is our registration or their server, never the patient's authorisation.
		return tokens{}, fmt.Errorf("dexcom: token request answered %d %.40q", status, e.Error)
	}
	var t tokens
	if err := json.Unmarshal(body, &t); err != nil || t.Access == "" || t.Refresh == "" || t.ExpiresIn <= 0 {
		return tokens{}, errors.New("dexcom: the token answer is not complete")
	}
	return t, nil
}

// dataRange says from when to when the account has readings. ok is false when it has none.
func (c *Client) dataRange(ctx context.Context, accessToken string) (start, end time.Time, ok bool, err error) {
	var out struct {
		EGVs *struct {
			Start, End struct {
				SystemTime systemTime `json:"systemTime"`
			}
		} `json:"egvs"`
	}
	if err := c.get(ctx, accessToken, "/v3/users/self/dataRange", nil, &out); err != nil {
		return start, end, false, err
	}
	if out.EGVs == nil || out.EGVs.Start.SystemTime.IsZero() || out.EGVs.End.SystemTime.IsZero() {
		return start, end, false, nil
	}
	return out.EGVs.Start.SystemTime.Time, out.EGVs.End.SystemTime.Time, true, nil
}

type record struct {
	ID         string     `json:"recordId"`
	SystemTime systemTime `json:"systemTime"`
	Value      *float64   `json:"value"`
	Unit       string     `json:"unit"`
	Status     *string    `json:"status"`
	Trend      *string    `json:"trend"`
}

// readings are the estimated glucose values with from <= time < to, at most 30 days.
func (c *Client) readings(ctx context.Context, accessToken string, from, to time.Time) ([]record, error) {
	const layout = "2006-01-02T15:04:05"
	var out struct {
		Records []record `json:"records"`
	}
	err := c.get(ctx, accessToken, "/v3/users/self/egvs",
		url.Values{"startDate": {from.UTC().Format(layout)}, "endDate": {to.UTC().Format(layout)}}, &out)
	return out.Records, err
}

func (c *Client) get(ctx context.Context, accessToken, path string, query url.Values, out any) error {
	u := c.baseURL + path
	if len(query) > 0 {
		u += "?" + query.Encode()
	}
	req, err := http.NewRequestWithContext(ctx, http.MethodGet, u, nil)
	if err != nil {
		return err
	}
	req.Header.Set("Authorization", "Bearer "+accessToken)
	status, body, err := c.do(req)
	switch {
	case err != nil:
		return err
	case status == http.StatusUnauthorized:
		return errUnauthorized
	case status != http.StatusOK:
		return fmt.Errorf("dexcom: %s answered %d", path, status)
	}
	if err := json.Unmarshal(body, out); err != nil {
		return fmt.Errorf("dexcom: %s: unreadable answer: %w", path, err)
	}
	return nil
}

func (c *Client) do(req *http.Request) (int, []byte, error) {
	req.Header.Set("Accept", "application/json")
	resp, err := c.http.Do(req)
	if err != nil {
		return 0, nil, fmt.Errorf("dexcom: %w", err)
	}
	defer resp.Body.Close()
	body, err := io.ReadAll(io.LimitReader(resp.Body, maxBodyBytes+1))
	if err != nil {
		return 0, nil, fmt.Errorf("dexcom: %w", err)
	}
	if len(body) > maxBodyBytes {
		return 0, nil, errors.New("dexcom: the answer is too large")
	}
	return resp.StatusCode, body, nil
}

// systemTime is the UTC time of Dexcom, which comes with or without the "Z".
type systemTime struct{ time.Time }

func (t *systemTime) UnmarshalJSON(b []byte) error {
	var s *string
	if err := json.Unmarshal(b, &s); err != nil || s == nil || *s == "" {
		return err
	}
	at, err := time.Parse(time.RFC3339Nano, *s)
	if err != nil {
		at, err = time.Parse("2006-01-02T15:04:05.999999999", *s)
	}
	t.Time = at.UTC()
	return err
}

// trends of Dexcom that say something. The others (none, unknown, notComputable, rateOutOfRange) do not.
var trends = map[string]string{
	"doubleUp": domain.TrendRisingFast, "singleUp": domain.TrendRisingFast, "fortyFiveUp": domain.TrendRising,
	"flat":          domain.TrendStable,
	"fortyFiveDown": domain.TrendFalling, "singleDown": domain.TrendFallingFast, "doubleDown": domain.TrendFallingFast,
}

// reading turns a Dexcom record into one of ours. ok is false when it has no value.
func (r record) reading(deviceID uuid.UUID) (domain.ReadingInput, bool) {
	value := 0
	switch {
	case r.Value != nil:
		v := *r.Value
		// An account may use mmol/L. No sensor goes above 30 mmol/L, nor below 39 mg/dL.
		if r.Unit == "mmol/L" && v < 39 {
			v *= 18.018
		}
		value = int(math.Round(v))
	case r.Status != nil && *r.Status == "low":
		value = lowValue
	case r.Status != nil && *r.Status == "high":
		value = highValue
	default:
		return domain.ReadingInput{}, false
	}
	trend := domain.TrendUnknown
	if r.Trend != nil && trends[*r.Trend] != "" {
		trend = trends[*r.Trend]
	}
	return domain.ReadingInput{
		IdempotencyKey: "dexcom:" + r.ID, MeasuredAt: r.SystemTime.Time, ValueMgDl: value,
		Trend: trend, Source: domain.SourceCGM, DeviceID: &deviceID,
	}, r.ID != ""
}
