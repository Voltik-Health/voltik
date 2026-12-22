// Package prediction calls Voltik's prediction service (ml/app) for 30-minute
// glucose forecasts, stores them in glucose_predictions and raises the
// predicted_low alert (DVT-81, docs/prediction.md).
package prediction

import (
	"bytes"
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"net/http"
	"strings"
	"time"

	"github.com/voltik/voltik/backend/internal/domain"
)

// requestTimeout caps every call to the prediction service.
const requestTimeout = 2 * time.Second

// CarbEvent is an eaten meal expressed strictly as relative time and grams.
type CarbEvent struct {
	MinutesAgo float64 `json:"minutes_ago"`
	Grams      float64 `json:"grams"`
}

// InsulinEvent is a rapid-acting dose expressed strictly as relative time and units.
type InsulinEvent struct {
	MinutesAgo float64 `json:"minutes_ago"`
	Units      float64 `json:"units"`
}

// PredictRequest mirrors FastAPI's schema with zero user identifiers or PII.
type PredictRequest struct {
	CGM60m        []float64      `json:"cgm_60m"`
	CarbsEvents   []CarbEvent    `json:"carbs_events"`
	InsulinEvents []InsulinEvent `json:"insulin_events"`
	MinuteOfDay   int            `json:"minute_of_day"`
}

// PredictResponse is returned by POST /predict.
type PredictResponse struct {
	PredictedMgDl int    `json:"predicted_mg_dl"`
	CiLowMgDl     int    `json:"ci_low_mg_dl"`
	CiHighMgDl    int    `json:"ci_high_mg_dl"`
	ModelVersion  string `json:"model_version"`
}

// Client calls the prediction service over the private Docker network.
type Client struct {
	baseURL string
	http    *http.Client
}

// NewClient returns a client for the service at baseURL (config.MLServiceURL).
func NewClient(baseURL string) *Client {
	return &Client{baseURL: baseURL, http: &http.Client{Timeout: requestTimeout}}
}

// Predict sends the anonymous numbers of one forecast to POST /predict.
func (c *Client) Predict(ctx context.Context, req PredictRequest) (PredictResponse, error) {
	payload, err := json.Marshal(req)
	if err != nil {
		return PredictResponse{}, fmt.Errorf("marshal predict request: %w", err)
	}
	httpReq, err := http.NewRequestWithContext(ctx, http.MethodPost, c.baseURL+"/predict", bytes.NewReader(payload))
	if err != nil {
		return PredictResponse{}, fmt.Errorf("build predict request: %w", err)
	}
	httpReq.Header.Set("Content-Type", "application/json")

	resp, err := c.http.Do(httpReq)
	if err != nil {
		return PredictResponse{}, fmt.Errorf("call ML service: %w", err)
	}
	defer resp.Body.Close()

	body, err := io.ReadAll(io.LimitReader(resp.Body, 64<<10))
	if err != nil {
		return PredictResponse{}, fmt.Errorf("read ML response: %w", err)
	}
	if resp.StatusCode != http.StatusOK {
		return PredictResponse{}, fmt.Errorf("ML service status %d: %s", resp.StatusCode, strings.TrimSpace(string(body)))
	}

	var out PredictResponse
	if err := json.Unmarshal(body, &out); err != nil {
		return PredictResponse{}, fmt.Errorf("decode ML response: %w", err)
	}
	if err := validateResponse(out); err != nil {
		return PredictResponse{}, err
	}
	return out, nil
}

func validateResponse(r PredictResponse) error {
	if r.ModelVersion == "" {
		return errors.New("ML response missing model_version")
	}
	if r.CiLowMgDl < domain.MinGlucoseMgDl || r.CiHighMgDl > domain.MaxGlucoseMgDl ||
		r.CiLowMgDl > r.PredictedMgDl || r.PredictedMgDl > r.CiHighMgDl {
		return fmt.Errorf("ML response out of physiological bounds: %d [%d, %d]",
			r.PredictedMgDl, r.CiLowMgDl, r.CiHighMgDl)
	}
	return nil
}
