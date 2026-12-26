package service

import (
	"context"
	"encoding/json"
	"io"
	"log/slog"
	"testing"
	"time"

	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/gemini"
)

// timedAI keeps how long it was given to answer.
type timedAI struct{ given time.Duration }

func (*timedAI) Configured() bool { return true }
func (a *timedAI) GenerateJSON(ctx context.Context, _ string, _ *gemini.Image, _ map[string]any, out any) (string, error) {
	if end, ok := ctx.Deadline(); ok {
		a.given = time.Until(end)
	}
	return "test", json.Unmarshal([]byte(`{"summary":"Correu bem.","work_impact":"Sem mudanças."}`), out)
}

// Every report waits for its summary, also the one a clinician makes in the app
// (DVT-88). The apps give up after 20 seconds, with the report already saved.
func TestSummaryIsFasterThanTheApps(t *testing.T) {
	ai := &timedAI{}
	h := NewHistory(nil, ai, nil, nil, slog.New(slog.NewTextHandler(io.Discard, nil)))
	now := time.Now()
	stats := domain.ComputeStats([]domain.Point{{At: now.Add(-time.Hour), Value: 120}, {At: now.Add(-50 * time.Minute), Value: 125}},
		now.Add(-24*time.Hour), now, domain.DefaultThresholds, 0)
	if summary, _ := h.summary(context.Background(), stats, nil, 1); summary == nil {
		t.Fatal("no summary")
	}
	if ai.given <= 0 || ai.given >= 20*time.Second {
		t.Errorf("Iris has %s to answer, want less than 20 s", ai.given)
	}
}
