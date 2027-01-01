// Package config reads the API configuration from environment variables.
// Real values come from each environment's .env file on the server, never from Git.
package config

import (
	"encoding/base64"
	"errors"
	"fmt"
	"net/url"
	"os"
	"strconv"
	"strings"

	"github.com/voltik/voltik/backend/internal/encryption"
	"github.com/voltik/voltik/backend/internal/integrations/dexcom"
)

// Shortest JWT_SECRET accepted: HS256 needs at least 256 bits.
const minJWTSecretLength = 32

// shortcut: a public Jitsi server that asks for no account, only for the demo with fictitious data; real patients need one of ours in the EU (ADR 0013).
const defaultVideoBaseURL = "https://meet.ffmuc.net"

// Connections of each API instance. PostgreSQL accepts 100 in all by default,
// shared by the instances (two during a blue/green deploy) and the people
// connected to it.
const (
	defaultDatabaseMaxConns = 10
	minDatabaseMaxConns     = 4
	maxDatabaseMaxConns     = 40
)

type Config struct {
	Environment      string          // local | staging | production
	Port             string          // HTTP port inside the container
	DatabaseURL      string          // connection URL, using the voltik_api role
	DatabaseMaxConns int32           // connections in the pool of this instance
	CORSOrigins      map[string]bool // frontend origins allowed to call the API
	JWTSecret        []byte          // signs the Voltik session tokens

	// Sign-in providers. A provider without configuration answers 503.
	GoogleClientIDs   []string // web and Android OAuth client IDs
	MicrosoftClientID string   // Microsoft Entra app registration
	AppleClientIDs    []string // Services ID (web) and bundle ID
	FacebookAppID     string
	FacebookAppSecret string

	// Health data (DVT-79). Locally and in staging every integration is
	// optional: without it the API still works and says in the log what is
	// off. Production needs Firebase (alerts must reach the phones) and its
	// public https URL; SMS may stay on log until there is a provider account.
	PublicURL              string // public base URL, for signed file links and the Nightscout URL
	FirebaseCredentials    []byte // service-account JSON of the Firebase project (push)
	GeminiAPIKey           string // meal photos and report summaries
	GeminiModel            string
	OpenFoodFactsUserAgent string // Open Food Facts asks for an app name and a contact email
	SMSProvider            string // log | twilio
	TwilioAccountSID       string
	TwilioAuthToken        string
	TwilioFrom             string
	SimulatorEnabled       bool   // CGM simulator for the demo sensors; never in production
	MLServiceURL           string // prediction service (ml/app); empty: no forecasts, the app shows none

	// Messages and teleconsultations (DVT-89).
	VideoBaseURL string // Jitsi server of the video consultations

	// Dexcom accounts (DVT-85). Without DEXCOM_CLIENT_ID they are off.
	DexcomClientID     string
	DexcomClientSecret string
	DexcomRedirectURI  string // registered at developer.dexcom.com
	DexcomBaseURL      string
	EncryptionKey      []byte // encrypts the tokens of the connected accounts
}

// Load reads the environment and reports every missing or invalid variable at once.
func Load() (Config, error) {
	c := Config{
		Environment:       getOr("ENVIRONMENT", "local"),
		Port:              getOr("PORT", "8080"),
		DatabaseURL:       os.Getenv("DATABASE_URL"),
		CORSOrigins:       map[string]bool{},
		JWTSecret:         []byte(os.Getenv("JWT_SECRET")),
		GoogleClientIDs:   list("GOOGLE_CLIENT_IDS"),
		MicrosoftClientID: strings.TrimSpace(os.Getenv("MICROSOFT_CLIENT_ID")),
		AppleClientIDs:    list("APPLE_CLIENT_IDS"),
		FacebookAppID:     strings.TrimSpace(os.Getenv("FACEBOOK_APP_ID")),
		FacebookAppSecret: strings.TrimSpace(os.Getenv("FACEBOOK_APP_SECRET")),
	}
	for _, o := range list("CORS_ORIGINS") {
		c.CORSOrigins[o] = true
	}
	publicURL := strings.TrimSpace(os.Getenv("PUBLIC_URL"))
	c.PublicURL = strings.TrimRight(getOr("PUBLIC_URL", "http://localhost:"+c.Port), "/")
	c.MLServiceURL = strings.TrimRight(strings.TrimSpace(os.Getenv("ML_SERVICE_URL")), "/")
	c.VideoBaseURL = strings.TrimRight(strings.TrimSpace(getOr("VIDEO_BASE_URL", defaultVideoBaseURL)), "/")
	c.GeminiAPIKey = strings.TrimSpace(os.Getenv("GEMINI_API_KEY"))
	c.GeminiModel = strings.TrimSpace(os.Getenv("GEMINI_MODEL"))
	c.OpenFoodFactsUserAgent = getOr("OPENFOODFACTS_USER_AGENT", "Voltik/1.0 (voltik.startup@gmail.com)")
	c.SMSProvider = getOr("SMS_PROVIDER", "log")
	c.TwilioAccountSID = strings.TrimSpace(os.Getenv("TWILIO_ACCOUNT_SID"))
	c.TwilioAuthToken = strings.TrimSpace(os.Getenv("TWILIO_AUTH_TOKEN"))
	c.TwilioFrom = strings.TrimSpace(os.Getenv("TWILIO_FROM"))
	c.SimulatorEnabled = os.Getenv("SIMULATOR_ENABLED") == "true"

	var errs []error
	if err := c.loadDexcom(); err != nil {
		errs = append(errs, err)
	}
	creds, err := firebaseCredentials()
	if err != nil {
		errs = append(errs, err)
	}
	c.FirebaseCredentials = creds
	switch c.Environment {
	case "local", "staging", "production":
	default:
		errs = append(errs, fmt.Errorf("ENVIRONMENT must be local, staging or production, not %q", c.Environment))
	}
	if c.DatabaseURL == "" {
		errs = append(errs, errors.New("DATABASE_URL is required"))
	}
	c.DatabaseMaxConns = defaultDatabaseMaxConns
	if raw := strings.TrimSpace(os.Getenv("DATABASE_MAX_CONNS")); raw != "" {
		n, err := strconv.Atoi(raw)
		if err != nil || n < minDatabaseMaxConns || n > maxDatabaseMaxConns {
			errs = append(errs, fmt.Errorf("DATABASE_MAX_CONNS must be a number from %d to %d, not %q", minDatabaseMaxConns, maxDatabaseMaxConns, raw))
		} else {
			c.DatabaseMaxConns = int32(n)
		}
	}
	if len(c.JWTSecret) < minJWTSecretLength {
		errs = append(errs, fmt.Errorf("JWT_SECRET must have at least %d characters (openssl rand -hex 32)", minJWTSecretLength))
	}
	if (c.FacebookAppID == "") != (c.FacebookAppSecret == "") {
		errs = append(errs, errors.New("FACEBOOK_APP_ID and FACEBOOK_APP_SECRET go together"))
	}
	switch c.SMSProvider {
	case "log":
	case "twilio":
		if c.TwilioAccountSID == "" || c.TwilioAuthToken == "" || c.TwilioFrom == "" {
			errs = append(errs, errors.New("SMS_PROVIDER=twilio needs TWILIO_ACCOUNT_SID, TWILIO_AUTH_TOKEN and TWILIO_FROM"))
		}
	default:
		errs = append(errs, fmt.Errorf("SMS_PROVIDER must be log or twilio, not %q", c.SMSProvider))
	}
	if c.SimulatorEnabled && c.Environment == "production" {
		errs = append(errs, errors.New("SIMULATOR_ENABLED cannot be true in production: the simulator writes fictitious readings"))
	}
	if !strings.HasPrefix(c.PublicURL, "http://") && !strings.HasPrefix(c.PublicURL, "https://") {
		errs = append(errs, fmt.Errorf("PUBLIC_URL must start with http:// or https://, not %q", c.PublicURL))
	}
	if c.MLServiceURL != "" && !strings.HasPrefix(c.MLServiceURL, "http://") && !strings.HasPrefix(c.MLServiceURL, "https://") {
		errs = append(errs, fmt.Errorf("ML_SERVICE_URL must start with http:// or https://, not %q", c.MLServiceURL))
	}
	if u, err := url.Parse(c.VideoBaseURL); err != nil || u.Scheme != "https" || u.Host == "" || u.RawQuery != "" || u.Fragment != "" {
		errs = append(errs, fmt.Errorf("VIDEO_BASE_URL must be the https:// address of a Jitsi server, not %q", c.VideoBaseURL))
	}
	if c.Environment == "production" {
		if len(c.FirebaseCredentials) == 0 {
			errs = append(errs, errors.New("FIREBASE_CREDENTIALS_FILE or FIREBASE_CREDENTIALS_BASE64 is required in production: without it no alert reaches a phone"))
		}
		if !strings.HasPrefix(publicURL, "https://") {
			errs = append(errs, errors.New("PUBLIC_URL must be the public https:// address of the API in production (signed file links and the Nightscout URL use it)"))
		}
	}
	return c, errors.Join(errs...)
}

// loadDexcom reads the app registered at developer.dexcom.com. The redirect
// URI and the key may be there without it: then Dexcom is off.
func (c *Config) loadDexcom() error {
	c.DexcomClientID = strings.TrimSpace(os.Getenv("DEXCOM_CLIENT_ID"))
	c.DexcomClientSecret = strings.TrimSpace(os.Getenv("DEXCOM_CLIENT_SECRET"))
	if c.DexcomClientID == "" && c.DexcomClientSecret == "" {
		return nil
	}
	var errs []error
	if c.DexcomClientID == "" || c.DexcomClientSecret == "" {
		errs = append(errs, errors.New("DEXCOM_CLIENT_ID and DEXCOM_CLIENT_SECRET go together"))
	}
	c.DexcomRedirectURI = strings.TrimSpace(getOr("DEXCOM_REDIRECT_URI", c.PublicURL+"/v1/integrations/dexcom/callback"))
	if u, err := url.Parse(c.DexcomRedirectURI); err != nil || u.Host == "" || u.Path != "/v1/integrations/dexcom/callback" ||
		(u.Scheme != "https" && (u.Scheme != "http" || c.Environment != "local")) {
		errs = append(errs, fmt.Errorf("DEXCOM_REDIRECT_URI must be the https:// address of the API that ends in /v1/integrations/dexcom/callback, not %q", c.DexcomRedirectURI))
	}
	// Each region has its server. Production follows real patients in Portugal.
	fallback := dexcom.Sandbox
	if c.Environment == "production" {
		fallback = dexcom.EU
	}
	c.DexcomBaseURL = strings.TrimRight(strings.TrimSpace(getOr("DEXCOM_BASE_URL", fallback)), "/")
	switch c.DexcomBaseURL {
	case dexcom.Sandbox:
		if c.Environment == "production" {
			errs = append(errs, errors.New("DEXCOM_BASE_URL cannot be the sandbox in production: its readings are fictitious"))
		}
	case dexcom.EU, dexcom.US, dexcom.Japan:
	default:
		errs = append(errs, fmt.Errorf("DEXCOM_BASE_URL must be %s, %s, %s or %s, not %q", dexcom.Sandbox, dexcom.EU, dexcom.US, dexcom.Japan, c.DexcomBaseURL))
	}
	key, err := encryption.ParseKey(os.Getenv("ENCRYPTION_KEY"))
	if err != nil {
		errs = append(errs, fmt.Errorf("ENCRYPTION_KEY, needed by Dexcom, %w", err))
	}
	c.EncryptionKey = key
	return errors.Join(errs...)
}

// firebaseCredentials reads the service-account JSON from the file named by
// FIREBASE_CREDENTIALS_FILE, or from FIREBASE_CREDENTIALS_BASE64.
func firebaseCredentials() ([]byte, error) {
	if path := strings.TrimSpace(os.Getenv("FIREBASE_CREDENTIALS_FILE")); path != "" {
		b, err := os.ReadFile(path)
		if err != nil {
			return nil, fmt.Errorf("FIREBASE_CREDENTIALS_FILE: %w", err)
		}
		return b, nil
	}
	if enc := strings.TrimSpace(os.Getenv("FIREBASE_CREDENTIALS_BASE64")); enc != "" {
		b, err := base64.StdEncoding.DecodeString(enc)
		if err != nil {
			return nil, fmt.Errorf("FIREBASE_CREDENTIALS_BASE64 is not valid base64: %w", err)
		}
		return b, nil
	}
	return nil, nil
}

func getOr(key, fallback string) string {
	if v := os.Getenv(key); v != "" {
		return v
	}
	return fallback
}

// list reads a comma-separated variable, ignoring blanks.
func list(key string) []string {
	var out []string
	for _, v := range strings.Split(os.Getenv(key), ",") {
		if v = strings.TrimSpace(v); v != "" {
			out = append(out, v)
		}
	}
	return out
}
