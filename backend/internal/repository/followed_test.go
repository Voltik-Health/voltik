package repository

import (
	"context"
	"testing"

	"github.com/jackc/pgx/v5"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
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
