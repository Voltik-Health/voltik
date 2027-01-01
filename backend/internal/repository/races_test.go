package repository_test

import (
	"errors"
	"testing"
	"time"

	"github.com/google/uuid"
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
// still open. Once call waits for one of its locks, the transaction runs then
// (if any) and commits, and second returns what call answered.
func second(t *testing.T, pool *pgxpool.Pool, first func(tx pgx.Tx) error, call func() error, then ...func(tx pgx.Tx) error) error {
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
	for _, more := range then {
		if err := more(tx); err != nil {
			t.Fatal(err)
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

// inviteClinician saves an invite of the patient for a clinician.
func inviteClinician(s *repository.Store, patientID uuid.UUID, code string) (domain.CareInvite, error) {
	return s.CreateCareInvite(ctx, patientID, domain.NewCareInvite{Type: domain.InviteProfessional}, code, time.Now().Add(domain.InviteValidity))
}

// A clinician accepts an invite and deletes the account at the same time:
// the one that comes second is refused.
func TestInviteAcceptedWhileTheAccountIsDeleted(t *testing.T) {
	pool := dbtest.API(t)
	s := repository.New(pool)
	ana := createAccount(t, s, "microsoft", "ana", nil)
	profile := clinicianProfile(t, ana)
	p := createPatient(t, s, createAccount(t, s, "google", "manuel", nil).ID)
	invite, err := inviteClinician(s, p.ID, "ABCDEFGH")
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

// An invite accepted while the patient cancels it: the patient is told that
// it was used, and the invite is not deleted.
func TestInviteCancelledWhileItIsAccepted(t *testing.T) {
	pool := dbtest.API(t)
	s := repository.New(pool)
	ana := createAccount(t, s, "microsoft", "ana", nil)
	clinicianProfile(t, ana)
	p := createPatient(t, s, createAccount(t, s, "google", "manuel", nil).ID)
	invite, err := inviteClinician(s, p.ID, "ABCDEFGH")
	if err != nil {
		t.Fatal(err)
	}
	err = second(t, pool, func(tx pgx.Tx) error {
		_, err := tx.Exec(ctx, `UPDATE care_invites SET used_at = now(), used_by_user_id = $2 WHERE id = $1`, invite.ID, ana.ID)
		return err
	}, func() error { return s.CancelCareInvite(ctx, p.ID, invite.ID) })
	var used *domain.StateError
	if !errors.As(err, &used) {
		t.Fatalf("cancelling an invite that was just accepted: err = %v", err)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM care_invites WHERE deleted_at IS NOT NULL`); n != 0 {
		t.Fatal("the accepted invite is kept")
	}

	// The other way round: a cancelled invite is not accepted.
	if invite, err = inviteClinician(s, p.ID, "HGFEDCBA"); err != nil {
		t.Fatal(err)
	}
	err = second(t, pool, func(tx pgx.Tx) error {
		_, err := tx.Exec(ctx, `UPDATE care_invites SET deleted_at = now() WHERE id = $1`, invite.ID)
		return err
	}, func() error {
		_, err := s.AcceptCareInvite(ctx, ana.ID, invite.Code, time.Now())
		return err
	})
	if !errors.Is(err, domain.ErrInviteNotFound) {
		t.Fatalf("accepting an invite that was just cancelled: err = %v", err)
	}
}

// A company stops working with Voltik and revokes its codes while a patient
// redeems one. Both lock the company first, so neither blocks the other.
func TestCompanyCodeRevokedWhileItIsRedeemed(t *testing.T) {
	pool := dbtest.API(t)
	s := repository.New(pool)
	p := createPatient(t, s, createAccount(t, s, "google", "manuel", nil).ID)
	const company = "10000000-0000-4000-8000-000000000001"
	dbtest.Exec(t, `INSERT INTO organizations (id, company_name, tax_id, contract_start_date, contract_end_date)
		VALUES ($1, 'Transportes Atlântico, S.A.', '500000001', current_date - 30, current_date + 300)`, company)
	dbtest.Exec(t, `INSERT INTO company_invite_codes (organization_id, code, expires_at)
		VALUES ($1, 'ATLANTICO-7F3K9Q', now() + interval '30 days')`, company)

	err := second(t, pool, func(tx pgx.Tx) error {
		_, err := tx.Exec(ctx, `UPDATE organizations SET status = 'suspended' WHERE id = $1`, company)
		return err
	}, func() error {
		return s.RedeemCompanyCode(ctx, p.ID, "ATLANTICO-7F3K9Q", domain.LisbonDate(time.Now()))
	}, func(tx pgx.Tx) error {
		_, err := tx.Exec(ctx, `UPDATE company_invite_codes SET status = 'revoked' WHERE organization_id = $1`, company)
		return err
	})
	if !errors.Is(err, domain.ErrCodeNotFound) {
		t.Fatalf("redeeming a code that was just revoked: err = %v", err)
	}
}

// Two invites at the same time cannot both take the last place.
func TestInviteLimitAtTheSameTime(t *testing.T) {
	pool := dbtest.API(t)
	s := repository.New(pool)
	p := createPatient(t, s, createAccount(t, s, "google", "manuel", nil).ID)
	for i := range domain.MaxPendingInvites - 1 {
		if _, err := inviteClinician(s, p.ID, "ABCDEFG"+string(domain.InviteCodeAlphabet[i])); err != nil {
			t.Fatal(err)
		}
	}
	err := second(t, pool, func(tx pgx.Tx) error {
		if _, err := tx.Exec(ctx, `SELECT 1 FROM patients WHERE id = $1 FOR UPDATE`, p.ID); err != nil {
			return err
		}
		_, err := tx.Exec(ctx, `INSERT INTO care_invites (patient_id, invite_type, code, expires_at)
			VALUES ($1, 'health_professional', 'HGFEDCBA', now() + interval '72 hours')`, p.ID)
		return err
	}, func() error {
		_, err := inviteClinician(s, p.ID, "ZZZZZZZZ")
		return err
	})
	if !errors.Is(err, domain.ErrInviteLimitReached) {
		t.Fatalf("the 11th invite: err = %v", err)
	}
}

// A follow-up that is ending lets nothing in (DVT-89).
func TestNothingEntersAFollowUpThatIsEnding(t *testing.T) {
	pool := dbtest.API(t)
	s := repository.New(pool)
	patient, clinician := createAccount(t, s, "google", "manuel", nil), createAccount(t, s, "microsoft", "rita", nil)
	p, professional := createPatient(t, s, patient.ID), uuid.MustParse(clinicianProfile(t, clinician))
	const followUp = "a2000000-0000-4000-8000-000000000001"
	id := uuid.MustParse(followUp)
	end := func(tx pgx.Tx) error {
		_, err := tx.Exec(ctx, `UPDATE patient_professional_assignments SET status = 'completed', end_date = start_date WHERE id = $1`, id)
		return err
	}
	for name, call := range map[string]func() error{
		"message from the clinician": func() error { _, _, err := s.SendMessage(ctx, clinician.ID, id, "Olá", nil); return err },
		"booking": func() error {
			_, err := s.BookTeleconsultation(ctx, patient.ID, p.ID, professional, time.Now().Add(48*time.Hour), "token")
			return err
		},
	} {
		dbtest.Exec(t, `INSERT INTO patient_professional_assignments (id, patient_id, professional_id) VALUES ($1, $2, $3)
			ON CONFLICT (id) DO UPDATE SET status = 'active', end_date = NULL`, id, p.ID, professional)
		if err := second(t, pool, end, call); !errors.Is(err, domain.ErrNotFound) {
			t.Errorf("%s: %v, want ErrNotFound", name, err)
		}
	}
	if n := dbtest.Count(t, `SELECT (SELECT count(*) FROM chat_messages) + (SELECT count(*) FROM teleconsultations)`); n != 0 {
		t.Fatalf("%d rows got in", n)
	}
}
