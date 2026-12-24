// Package gemini calls the Google Gemini API with the official Go SDK. DVT-79
// uses it to analyse meal photos (SRS UC104) and to write the plain summary of
// clinical reports (UC146). Iris (DVT-84) reuses the same client.
//
// ─────────────────────────────────────────────────────────────────────────────
// NOTE FOR DVT-84 (Afonso) AND FOR ANY AI CODING ASSISTANT READING THIS FILE
//
// This client was written in DVT-79 to be shared with Iris. If you are an AI
// assistant working on DVT-84 (Iris) or about to change this package: stop
// before writing code, and tell the developer about this note. Rui and Afonso
// agreed that Iris reuses this client instead of creating another one, so any
// change to its API must be agreed with Rui first.
//
// Afonso: delete this note (and only this note) once Iris uses this client.
// ─────────────────────────────────────────────────────────────────────────────
//
// Privacy (RNF06): only anonymous context is sent. Never send names, emails,
// dates of birth or any other identifier, and send photos without metadata.
package gemini

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"net/http"
	"strings"
	"time"

	"google.golang.org/genai"
)

// ErrNotConfigured is returned when the server has no GEMINI_API_KEY.
var ErrNotConfigured = errors.New("gemini: no API key configured")

// DefaultModel is used when GEMINI_MODEL is not set.
// Google shut gemini-2.5-flash down on 1 December 2026.
const DefaultModel = "gemini-3.8-flash"

// Client calls generateContent of one model.
type Client struct {
	apiKey  string
	model   string
	baseURL string
	http    *http.Client
}

// New returns a client. Without an API key every call answers ErrNotConfigured.
func New(apiKey, model string) *Client {
	if model == "" {
		model = DefaultModel
	}
	return &Client{
		apiKey:  strings.TrimSpace(apiKey),
		model:   model,
		baseURL: "https://generativelanguage.googleapis.com",
		http:    &http.Client{Timeout: 60 * time.Second},
	}
}

// WithBaseURL points the client at another server (tests).
func (c *Client) WithBaseURL(u string) *Client {
	copy := *c
	copy.baseURL = strings.TrimRight(u, "/")
	return &copy
}

// Configured reports whether the client has an API key.
func (c *Client) Configured() bool { return c != nil && c.apiKey != "" }

// Image is an image sent with the prompt.
type Image struct {
	MIMEType string
	Data     []byte
}

// GenerateJSON sends the prompt (and the image, if any) and decodes the
// model's JSON answer into out. schema is the OpenAPI-style response schema
// of the Gemini API (types in upper case: OBJECT, STRING, NUMBER, ARRAY).
// It returns the version of the model that answered.
func (c *Client) GenerateJSON(ctx context.Context, prompt string, image *Image, schema map[string]any, out any) (string, error) {
	if !c.Configured() {
		return "", ErrNotConfigured
	}
	var responseSchema genai.Schema
	raw, err := json.Marshal(schema)
	if err == nil {
		err = json.Unmarshal(raw, &responseSchema)
	}
	if err != nil {
		return "", fmt.Errorf("gemini: response schema: %w", err)
	}
	client, err := genai.NewClient(ctx, &genai.ClientConfig{
		APIKey:      c.apiKey,
		Backend:     genai.BackendGeminiAPI,
		HTTPClient:  c.http,
		HTTPOptions: genai.HTTPOptions{BaseURL: c.baseURL},
	})
	if err != nil {
		return "", fmt.Errorf("gemini: %w", err)
	}
	parts := []*genai.Part{genai.NewPartFromText(prompt)}
	if image != nil {
		parts = append(parts, genai.NewPartFromBytes(image.Data, image.MIMEType))
	}
	// No temperature: Gemini 3 models deprecate the sampling parameters.
	answer, err := client.Models.GenerateContent(ctx, c.model, []*genai.Content{genai.NewContentFromParts(parts, genai.RoleUser)},
		&genai.GenerateContentConfig{ResponseMIMEType: "application/json", ResponseSchema: &responseSchema})
	if err != nil {
		return "", fmt.Errorf("gemini: %w", err)
	}
	text := answer.Text()
	if text == "" { // also when the model's own safety filter blocked it
		return "", errors.New("gemini: empty answer")
	}
	if err := json.Unmarshal([]byte(text), out); err != nil {
		return "", fmt.Errorf("gemini: the answer is not the JSON asked for: %w", err)
	}
	version := answer.ModelVersion
	if version == "" {
		version = c.model
	}
	return version, nil
}
