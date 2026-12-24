package repository_test

import (
	"testing"
	"time"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
)

// The newest migration can be undone and applied again on a database that is
// in use. The rows below are the ones of Iris (000008).
func TestNewestMigrationDownAndUp(t *testing.T) {
	s := newStore(t)
	p := createPatient(t, s, createAccount(t, s, "google", "manuel", nil).ID)
	if _, err := s.SaveIrisMessage(ctx, domain.IrisMessage{PatientID: p.ID, Question: "Olá?", Answer: "Olá.", Snapshot: []byte(`{}`), ModelVersion: "test-model"}); err != nil {
		t.Fatal(err)
	}
	now := time.Now()
	today := domain.LisbonDate(now)
	claim := func() {
		t.Helper()
		if insight, claimed, err := s.ClaimIrisInsight(ctx, p.ID, today, now); err != nil || !claimed || insight != nil {
			t.Fatalf("claim = %v %v %v", insight, claimed, err)
		}
	}
	claim()

	dbtest.DownAndUp(t)

	for sql, want := range map[string]int{
		// What was there before the migration stays.
		`SELECT count(*) FROM iris_chat_interactions`: 1,
		// What only the migration has is gone.
		`SELECT count(*) FROM iris_daily_insights`: 0,
	} {
		if got := dbtest.Count(t, sql); got != want {
			t.Errorf("%s = %d, want %d", sql, got, want)
		}
	}
	// The API can still use the table that was created again.
	claim()
}
