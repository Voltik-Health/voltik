package config

import (
	"strings"
	"testing"
)

const testSecret = "0123456789abcdef0123456789abcdef"

func setRequired(t *testing.T) {
	t.Setenv("DATABASE_URL", "postgres://voltik_api:x@localhost:5432/voltik")
	t.Setenv("JWT_SECRET", testSecret)
}

func TestLoadCORSOrigins(t *testing.T) {
	setRequired(t)
	t.Setenv("CORS_ORIGINS", "http://localhost:5173, https://app.example.com")
	c, err := Load()
	if err != nil {
		t.Fatal(err)
	}
	if !c.CORSOrigins["http://localhost:5173"] || !c.CORSOrigins["https://app.example.com"] {
		t.Fatalf("origins not loaded: %v", c.CORSOrigins)
	}
	if c.Environment != "local" || c.Port != "8080" {
		t.Fatalf("wrong defaults: %+v", c)
	}
}

func TestLoadProviders(t *testing.T) {
	setRequired(t)
	t.Setenv("GOOGLE_CLIENT_IDS", "web.apps.googleusercontent.com, android.apps.googleusercontent.com,")
	t.Setenv("FACEBOOK_APP_ID", "123")
	t.Setenv("FACEBOOK_APP_SECRET", "s3cret")
	c, err := Load()
	if err != nil {
		t.Fatal(err)
	}
	if len(c.GoogleClientIDs) != 2 || c.GoogleClientIDs[1] != "android.apps.googleusercontent.com" {
		t.Fatalf("google client ids = %q", c.GoogleClientIDs)
	}
	if c.MicrosoftClientID != "" || c.AppleClientIDs != nil {
		t.Fatalf("unset providers should stay empty: %+v", c)
	}
}

func TestLoadReportsEveryProblem(t *testing.T) {
	t.Setenv("ENVIRONMENT", "dev")
	t.Setenv("DATABASE_URL", "")
	t.Setenv("JWT_SECRET", "short")
	t.Setenv("FACEBOOK_APP_ID", "123")
	t.Setenv("FACEBOOK_APP_SECRET", "")
	_, err := Load()
	if err == nil {
		t.Fatal("expected an error")
	}
	for _, want := range []string{"ENVIRONMENT", "DATABASE_URL", "JWT_SECRET", "FACEBOOK_APP_SECRET"} {
		if !strings.Contains(err.Error(), want) {
			t.Errorf("error does not mention %s: %v", want, err)
		}
	}
}

func TestProductionNeedsPushAndHTTPS(t *testing.T) {
	setRequired(t)
	t.Setenv("ENVIRONMENT", "production")
	_, err := Load()
	if err == nil || !strings.Contains(err.Error(), "FIREBASE_CREDENTIALS") || !strings.Contains(err.Error(), "PUBLIC_URL") {
		t.Fatalf("production without Firebase and PUBLIC_URL must not start: %v", err)
	}
	t.Setenv("FIREBASE_CREDENTIALS_BASE64", "e30=") // {}: checked when the client is created
	t.Setenv("PUBLIC_URL", "http://api.voltik.pt")
	if _, err := Load(); err == nil || !strings.Contains(err.Error(), "https://") {
		t.Fatalf("production needs https: %v", err)
	}
	t.Setenv("PUBLIC_URL", "https://api.voltik.pt/")
	c, err := Load()
	if err != nil || c.PublicURL != "https://api.voltik.pt" || c.SMSProvider != "log" {
		t.Fatalf("a valid production configuration (SMS may stay on log): %+v %v", c.PublicURL, err)
	}

	t.Setenv("ENVIRONMENT", "staging")
	t.Setenv("FIREBASE_CREDENTIALS_BASE64", "")
	t.Setenv("PUBLIC_URL", "")
	if _, err := Load(); err != nil {
		t.Fatalf("staging may run without Firebase: %v", err)
	}
}

func TestLoadVideoBaseURL(t *testing.T) {
	setRequired(t)
	for value, want := range map[string]string{"": "https://meet.ffmuc.net", " https://video.voltik.pt/ ": "https://video.voltik.pt", "https://voltik.pt/video": "https://voltik.pt/video"} {
		t.Setenv("VIDEO_BASE_URL", value)
		if c, err := Load(); err != nil || c.VideoBaseURL != want {
			t.Errorf("VIDEO_BASE_URL=%q: %q %v, want %q", value, c.VideoBaseURL, err, want)
		}
	}
	for _, value := range []string{"meet.ffmuc.net", "http://meet.ffmuc.net", "https://", "https://meet.ffmuc.net?x=1", "https://meet.ffmuc.net/#x"} {
		t.Setenv("VIDEO_BASE_URL", value)
		if _, err := Load(); err == nil || !strings.Contains(err.Error(), "VIDEO_BASE_URL") {
			t.Errorf("VIDEO_BASE_URL=%q is accepted: %v", value, err)
		}
	}
}

func TestLoadDatabaseMaxConns(t *testing.T) {
	setRequired(t)
	for value, want := range map[string]int32{"": 10, "25": 25, " 4 ": 4, "40": 40} {
		t.Setenv("DATABASE_MAX_CONNS", value)
		if c, err := Load(); err != nil || c.DatabaseMaxConns != want {
			t.Errorf("DATABASE_MAX_CONNS=%q: %d %v, want %d", value, c.DatabaseMaxConns, err, want)
		}
	}
	for _, value := range []string{"0", "3", "41", "-1", "many"} {
		t.Setenv("DATABASE_MAX_CONNS", value)
		if _, err := Load(); err == nil || !strings.Contains(err.Error(), "DATABASE_MAX_CONNS") {
			t.Errorf("DATABASE_MAX_CONNS=%q is accepted: %v", value, err)
		}
	}
}
