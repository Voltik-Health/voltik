package database

import (
	"errors"
	"fmt"
	"io"
	"net"
	"testing"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"
)

func TestIsUnavailable(t *testing.T) {
	code := func(c string) error { return fmt.Errorf("query: %w", &pgconn.PgError{Code: c}) }
	for _, c := range []struct {
		name string
		err  error
		want bool
	}{
		{"connection refused", &net.OpError{Op: "dial", Err: errors.New("refused")}, true},
		{"connection closed", fmt.Errorf("query: %w", io.ErrUnexpectedEOF), true},
		{"connection failure", code("08006"), true},
		{"server stopping", code("57P01"), true},
		{"server starting", code("57P03"), true},
		{"too many connections", code("53300"), true},
		{"query out of time", code("57014"), true},
		{"wrong message (a bug)", code("08P01"), false},
		{"syntax error (a bug)", code("42601"), false},
		{"broken constraint", code("23505"), false},
		{"no rows", pgx.ErrNoRows, false},
		{"no error", nil, false},
	} {
		if got := IsUnavailable(c.err); got != c.want {
			t.Errorf("%s: %v, want %v", c.name, got, c.want)
		}
	}
}
