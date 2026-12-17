package repository

import (
	"context"
	"errors"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"

	"github.com/voltik/voltik/backend/internal/database"
	"github.com/voltik/voltik/backend/internal/domain"
)

// The care team (DVT-87). A patient whose account is waiting for deletion
// (patients.deleted_at or users.deleted_at) leaves the care team at once:
// every query here joins the live patient and its live user.

const inviteColumns = `i.id, i.patient_id, i.invite_type, i.code, i.permission_level, i.relationship, i.expires_at, i.created_at`

func scanInvite(row pgx.Row) (domain.CareInvite, error) {
	var i domain.CareInvite
	err := row.Scan(&i.ID, &i.PatientID, &i.Type, &i.Code, &i.PermissionLevel, &i.Relationship, &i.ExpiresAt, &i.CreatedAt)
	if errors.Is(err, pgx.ErrNoRows) {
		return i, domain.ErrNotFound
	}
	return i, err
}

// CreateCareInvite saves an invite (UC055, UC056). The patient row is locked
// so that two requests cannot both pass the limit of pending invites. A code
// already held by another pending invite is ErrInviteCodeTaken.
func (s *Store) CreateCareInvite(ctx context.Context, patientID uuid.UUID, n domain.NewCareInvite, code string, expiresAt time.Time) (domain.CareInvite, error) {
	var out domain.CareInvite
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var pending int
		err := tx.QueryRow(ctx, `
			SELECT (SELECT count(*) FROM care_invites
			         WHERE patient_id = p.id AND used_at IS NULL AND deleted_at IS NULL AND expires_at > now())
			  FROM patients p WHERE p.id = $1 AND p.deleted_at IS NULL
			   FOR NO KEY UPDATE OF p`, patientID).Scan(&pending)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrPatientProfileNotFound
		}
		if err != nil {
			return err
		}
		if pending >= domain.MaxPendingInvites {
			return domain.ErrInviteLimitReached
		}
		out, err = scanInvite(tx.QueryRow(ctx, `
			INSERT INTO care_invites AS i (patient_id, invite_type, code, permission_level, relationship, expires_at)
			VALUES ($1, $2, $3, $4, $5, $6)
			RETURNING `+inviteColumns,
			patientID, n.Type, code, n.PermissionLevel, n.Relationship, expiresAt))
		if database.IsUniqueViolation(err, "uq_care_invites_code") {
			return domain.ErrInviteCodeTaken
		}
		return err
	})
	return out, err
}

// ListPendingInvites returns the invites that can still be accepted (UC057).
func (s *Store) ListPendingInvites(ctx context.Context, patientID uuid.UUID) ([]domain.CareInvite, error) {
	rows, err := s.pool.Query(ctx, `
		SELECT `+inviteColumns+` FROM care_invites i
		 WHERE i.patient_id = $1 AND i.used_at IS NULL AND i.deleted_at IS NULL AND i.expires_at > now()
		 ORDER BY i.created_at DESC, i.id`, patientID)
	if err != nil {
		return nil, err
	}
	return pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.CareInvite, error) { return scanInvite(row) })
}

// CancelCareInvite deletes an unused invite (UC058). Its code stops working
// and becomes free again.
func (s *Store) CancelCareInvite(ctx context.Context, patientID, inviteID uuid.UUID) error {
	var used bool
	err := s.pool.QueryRow(ctx, `
		WITH target AS (
		    SELECT id, used_at IS NOT NULL AS used FROM care_invites
		     WHERE id = $1 AND patient_id = $2 AND deleted_at IS NULL),
		cancelled AS (
		    UPDATE care_invites SET deleted_at = now()
		     WHERE id IN (SELECT id FROM target WHERE NOT used))
		SELECT used FROM target`, inviteID, patientID).Scan(&used)
	if errors.Is(err, pgx.ErrNoRows) {
		return domain.ErrNotFound
	}
	if err != nil {
		return err
	}
	if used {
		return domain.InvalidState("This invite was already used. Revoke the caregiver or end the follow-up instead.")
	}
	return nil
}

// AcceptCareInvite links the caller to the patient of a pending invite
// (UC059, UC060): a caregiver link with the invite's level, or a clinical
// follow-up. A link or follow-up that existed before is reactivated, so a
// caregiver or clinician has one row per patient.
func (s *Store) AcceptCareInvite(ctx context.Context, userID uuid.UUID, code string, today time.Time) (domain.AcceptedInvite, error) {
	var out domain.AcceptedInvite
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var inviteID uuid.UUID
		var relationship *string
		err := tx.QueryRow(ctx, `
			SELECT i.id, i.invite_type, i.permission_level, i.relationship, p.id, p.user_id, u.full_name
			  FROM care_invites i
			  JOIN patients p ON p.id = i.patient_id AND p.deleted_at IS NULL
			  JOIN users u ON u.id = p.user_id AND u.deleted_at IS NULL
			 WHERE i.code = $1 AND i.used_at IS NULL AND i.deleted_at IS NULL AND i.expires_at > now()
			   FOR UPDATE OF i`, code).
			Scan(&inviteID, &out.Type, &out.PermissionLevel, &relationship, &out.PatientID, &out.PatientUserID, &out.PatientFullName)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrInviteNotFound
		}
		if err != nil {
			return err
		}
		if out.PatientUserID == userID {
			return domain.ErrSelfLink
		}
		if out.Type == domain.InviteCaregiver {
			var linkID uuid.UUID
			err = tx.QueryRow(ctx, `
				INSERT INTO caregiver_links (patient_id, caregiver_user_id, permission_level, status, linked_at, relationship)
				VALUES ($1, $2, $3, 'active', now(), $4)
				ON CONFLICT (patient_id, caregiver_user_id) DO UPDATE
				   SET permission_level = EXCLUDED.permission_level,
				       relationship = COALESCE(EXCLUDED.relationship, caregiver_links.relationship),
				       linked_at = CASE WHEN caregiver_links.status = 'active' THEN caregiver_links.linked_at ELSE now() END,
				       status = 'active', revoked_at = NULL, revocation_reason = NULL
				RETURNING id`, out.PatientID, userID, out.PermissionLevel, relationship).Scan(&linkID)
			if err != nil {
				return err
			}
			out.LinkID = &linkID
		} else {
			var professionalID uuid.UUID
			err = tx.QueryRow(ctx, `SELECT id FROM health_professionals WHERE user_id = $1 AND deleted_at IS NULL`, userID).
				Scan(&professionalID)
			if errors.Is(err, pgx.ErrNoRows) {
				return domain.ErrForbidden
			}
			if err != nil {
				return err
			}
			var assignmentID uuid.UUID
			err = tx.QueryRow(ctx, `
				INSERT INTO patient_professional_assignments (patient_id, professional_id, start_date, status)
				VALUES ($1, $2, $3, 'active')
				ON CONFLICT (patient_id, professional_id) DO UPDATE SET status = 'active', end_date = NULL
				RETURNING id`, out.PatientID, professionalID, today).Scan(&assignmentID)
			if err != nil {
				return err
			}
			out.AssignmentID = &assignmentID
		}
		_, err = tx.Exec(ctx, `UPDATE care_invites SET used_at = now(), used_by_user_id = $2 WHERE id = $1`, inviteID, userID)
		return err
	})
	if isSelfLink(err) {
		return domain.AcceptedInvite{}, domain.ErrSelfLink
	}
	return out, err
}

// isSelfLink is the error of the trigger prevent_self_clinical_linking().
func isSelfLink(err error) bool {
	return database.IsCheckViolation(err, "self_link")
}

// ExpireCareInvites deletes the invites whose time ran out (UC061), which
// frees their codes, and forgets the wrong codes older than a day.
func (s *Store) ExpireCareInvites(ctx context.Context, now time.Time) (int64, error) {
	tag, err := s.pool.Exec(ctx, `
		UPDATE care_invites SET deleted_at = now()
		 WHERE used_at IS NULL AND deleted_at IS NULL AND expires_at <= $1`, now)
	if err != nil {
		return 0, err
	}
	if _, err := s.pool.Exec(ctx, `DELETE FROM failed_code_attempts WHERE attempted_at < $1`, now.Add(-24*time.Hour)); err != nil {
		return 0, err
	}
	return tag.RowsAffected(), nil
}

// FailedCodes counts the user's wrong codes of a kind since the given
// instant, and returns when the oldest of them was typed.
func (s *Store) FailedCodes(ctx context.Context, userID uuid.UUID, kind string, since time.Time) (int, time.Time, error) {
	var n int
	var oldest *time.Time
	err := s.pool.QueryRow(ctx, `
		SELECT count(*), min(attempted_at) FROM failed_code_attempts
		 WHERE user_id = $1 AND code_kind = $2 AND attempted_at >= $3`, userID, kind, since).Scan(&n, &oldest)
	if err != nil || oldest == nil {
		return n, time.Time{}, err
	}
	return n, *oldest, nil
}

// RecordFailedCode remembers a wrong code.
func (s *Store) RecordFailedCode(ctx context.Context, userID uuid.UUID, kind string) error {
	_, err := s.pool.Exec(ctx, `INSERT INTO failed_code_attempts (user_id, code_kind) VALUES ($1, $2)`, userID, kind)
	return err
}
