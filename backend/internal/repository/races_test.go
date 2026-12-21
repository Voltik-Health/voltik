package repository_test

import (
	"errors"
	"testing"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/repository"
)

// Two requests at the same time. A statement sees only what was committed
// before it began, so a rule holds only when it is checked after the lock.
// These tests make the second request wait for the first on purpose.

// second makes the request call while a transaction that already ran first is
// still open. The transaction commits once call waits for one of its locks,
// and second returns what call answered.
func second(t *testing.T, pool *pgxpool.Pool, first func(tx pgx.Tx) error, call func() error) error {
	t.Helper()
	tx, err := pool.Begin(ctx)
	if err != nil {
		t.Fatal(err)
	}
	defer tx.Rollback(ctx)
	if err := first(tx); err != nil {
		t.Fatal(err)
	}
	answer := make(chan error, 1)
	go func() { answer <- call() }()
	for deadline := time.Now().Add(10 * time.Second); dbtest.Blocked(t) == 0; {
		select {
		case err := <-answer:
			t.Fatalf("the second request did not wait for the first: %v", err)
		case <-time.After(10 * time.Millisecond):
		}
		if time.Now().After(deadline) {
			t.Fatal("the second request neither waited nor answered")
		}
	}
	if err := tx.Commit(ctx); err != nil {
		t.Fatal(err)
	}
	return <-answer
}

// clinicianProfile gives the user a clinician profile and returns its id.
func clinicianProfile(t *testing.T, a domain.Account) string {
	t.Helper()
	const id = "40000000-0000-4000-8000-000000000001"
	dbtest.Exec(t, `INSERT INTO health_professionals (id, user_id, license_number, specialty_id) VALUES ($1, $2, 'LIC-1', 1)`, id, a.ID)
	return id
}

// A clinician accepts an invite and deletes the account at the same time:
// the one that comes second is refused.
func TestInviteAcceptedWhileTheAccountIsDeleted(t *testing.T) {
	pool := dbtest.API(t)
	s := repository.New(pool)
	ana := createAccount(t, s, "microsoft", "ana", nil)
	profile := clinicianProfile(t, ana)
	p := createPatient(t, s, createAccount(t, s, "google", "manuel", nil).ID)
	invite, err := s.CreateCareInvite(ctx, p.ID, domain.NewCareInvite{Type: domain.InviteProfessional}, "ABCDEFGH", time.Now().Add(domain.InviteValidity))
	if err != nil {
		t.Fatal(err)
	}

	err = second(t, pool, func(tx pgx.Tx) error {
		_, err := tx.Exec(ctx, `UPDATE users SET account_status = 'deactivated', deleted_at = now() WHERE id = $1`, ana.ID)
		return err
	}, func() error {
		_, err := s.AcceptCareInvite(ctx, ana.ID, invite.Code, time.Now())
		return err
	})
	if !errors.Is(err, domain.ErrUnauthenticated) {
		t.Fatalf("an account that was just deleted accepts an invite: err = %v", err)
	}

	dbtest.Exec(t, `UPDATE users SET account_status = 'active', deleted_at = NULL WHERE id = $1`, ana.ID)
	err = second(t, pool, func(tx pgx.Tx) error {
		if _, err := tx.Exec(ctx, `SELECT 1 FROM users WHERE id = $1 FOR SHARE`, ana.ID); err != nil {
			return err
		}
		_, err := tx.Exec(ctx, `INSERT INTO patient_professional_assignments (patient_id, professional_id) VALUES ($1, $2)`, p.ID, profile)
		return err
	}, func() error { return s.RequestDeletion(ctx, ana.ID, nil, meta) })
	if !errors.Is(err, domain.ErrProfessionalHasPatients) {
		t.Fatalf("the account is deleted with a patient who was just linked: err = %v", err)
	}
}
