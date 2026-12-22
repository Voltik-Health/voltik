package repository

import (
	"context"
	"testing"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"

	"github.com/voltik/voltik/backend/internal/database"
	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
)

// A list of followed patients cannot keep a connection of the pool for more
// than 15 seconds a query, and the limit ends with the list.
func TestListQueriesHaveATimeLimit(t *testing.T) {
	ctx := context.Background()
	s := New(dbtest.API(t))
	const limit = `SELECT current_setting('statement_timeout')`

	var during, after string
	if err := s.readList(ctx, func(tx pgx.Tx) error { return tx.QueryRow(ctx, limit).Scan(&during) }); err != nil {
		t.Fatal(err)
	}
	if err := s.pool.QueryRow(ctx, limit).Scan(&after); err != nil {
		t.Fatal(err)
	}
	if during != "15s" || after == during {
		t.Fatalf("the limit is %s in a list and %s after it", during, after)
	}
}

// The clinicians' lists take at most half of the pool: with all their places
// taken the next one waits, and the rest of the API still has connections.
func TestClinicianListsLeaveConnectionsFree(t *testing.T) {
	ctx := context.Background()
	s := New(dbtest.API(t))
	list := func(ctx context.Context) error {
		_, err := s.ListClinicianPatients(ctx, uuid.New(), domain.PatientListQuery{Filter: domain.ListAll}, time.Now(), domain.RequestMeta{})
		return err
	}
	places := int(s.pool.Config().MaxConns) / 2
	if cap(s.clinicianLists) != places {
		t.Fatalf("%d places, want %d", cap(s.clinicianLists), places)
	}
	var free []func()
	for range places {
		done, err := s.waitForClinicianList(ctx)
		if err != nil {
			t.Fatal(err)
		}
		free = append(free, done)
	}

	short, cancel := context.WithTimeout(ctx, 50*time.Millisecond)
	defer cancel()
	if err := list(short); !database.IsUnavailable(err) {
		t.Fatalf("a list without a place: err = %v, want one that answers 503", err)
	}
	if err := s.Ping(ctx); err != nil {
		t.Fatalf("the health check waits for the lists: %v", err)
	}
	for _, done := range free {
		done()
	}
	if err := list(ctx); err != nil {
		t.Fatalf("a list with places free: %v", err)
	}
	if len(s.clinicianLists) != 0 {
		t.Fatal("a list that ended keeps its place")
	}
}
