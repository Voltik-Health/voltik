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

// timedAI answers with summary and keeps how long it was given to do it.
type timedAI struct {
	summary string
	given   time.Duration
}

func (*timedAI) Configured() bool { return true }
func (a *timedAI) GenerateJSON(ctx context.Context, _ string, _ *gemini.Image, _ map[string]any, out any) (string, error) {
	if end, ok := ctx.Deadline(); ok {
		a.given = time.Until(end)
	}
	return "test", json.Unmarshal([]byte(`{"summary":"`+a.summary+`","work_impact":"Sem mudanças."}`), out)
}

func summaryWith(ai *timedAI) (*string, *string) {
	h := NewHistory(nil, ai, nil, nil, slog.New(slog.NewTextHandler(io.Discard, nil)))
	now := time.Now()
	stats := domain.ComputeStats([]domain.Point{{At: now.Add(-time.Hour), Value: 120}, {At: now.Add(-50 * time.Minute), Value: 125}},
		now.Add(-24*time.Hour), now, domain.DefaultThresholds, 0)
	return h.summary(context.Background(), stats, nil, 1)
}

// The summary of a report follows the same rules as the chat (ADR 0012).
func TestSummaryFollowsTheClinicalRules(t *testing.T) {
	for _, bad := range []string{"Reduza a insulina basal à noite.", "Tome 4 U ao jantar.", "Tem neuropatia diabética."} {
		if summary, impact := summaryWith(&timedAI{summary: bad}); summary != nil || impact == nil {
			t.Errorf("%q: summary %v, work impact %v", bad, summary, impact)
		}
	}
}

// Every report waits for its summary, also the one a clinician makes in the app
// (DVT-88). The apps give up after 20 seconds, with the report already saved.
func TestSummaryIsFasterThanTheApps(t *testing.T) {
	ai := &timedAI{summary: "Correu bem."}
	if summary, _ := summaryWith(ai); summary == nil {
		t.Fatal("no summary")
	}
	if ai.given <= 0 || ai.given >= 20*time.Second {
		t.Errorf("Iris has %s to answer, want less than 20 s", ai.given)
	}
}
