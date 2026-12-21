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

// CreateCareInvite saves an invite (UC055, UC056). The patient is locked so
// that two requests cannot both pass the limit of pending invites. A code
// already held by another pending invite is ErrInviteCodeTaken.
func (s *Store) CreateCareInvite(ctx context.Context, patientID uuid.UUID, n domain.NewCareInvite, code string, expiresAt time.Time) (domain.CareInvite, error) {
	var out domain.CareInvite
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		if err := lockPatient(ctx, tx, patientID); err != nil {
			return err
		}
		// Counted in a second statement, which sees the invite of a request that
		// held the lock until now.
		var pending int
		err := tx.QueryRow(ctx, `
			SELECT count(*) FROM care_invites
			 WHERE patient_id = $1 AND used_at IS NULL AND deleted_at IS NULL AND expires_at > now()`, patientID).Scan(&pending)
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
// and becomes free again. The lock waits for someone who is accepting the
// invite right now: the patient must know that the link exists.
func (s *Store) CancelCareInvite(ctx context.Context, patientID, inviteID uuid.UUID) error {
	return database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var used bool
		err := tx.QueryRow(ctx, `
			SELECT used_at IS NOT NULL FROM care_invites
			 WHERE id = $1 AND patient_id = $2 AND deleted_at IS NULL FOR UPDATE`, inviteID, patientID).Scan(&used)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrNotFound
		}
		if err != nil {
			return err
		}
		if used {
			return domain.InvalidState("This invite was already used. Revoke the caregiver or end the follow-up instead.")
		}
		_, err = tx.Exec(ctx, `UPDATE care_invites SET deleted_at = now() WHERE id = $1`, inviteID)
		return err
	})
}

// AcceptCareInvite links the caller to the patient of a pending invite
// (UC059, UC060): a caregiver link with the invite's level, or a clinical
// follow-up. A link or follow-up that existed before is reactivated, so a
// caregiver or clinician has one row per patient.
func (s *Store) AcceptCareInvite(ctx context.Context, userID uuid.UUID, code string, today time.Time) (domain.AcceptedInvite, error) {
	var out domain.AcceptedInvite
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		// The caller's account stays live until the link exists: one that is being
		// deleted at the same time gets no new patient (see RequestDeletion).
		var live bool
		err := tx.QueryRow(ctx, `SELECT TRUE FROM users WHERE id = $1 AND deleted_at IS NULL FOR SHARE`, userID).Scan(&live)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrUnauthenticated
		}
		if err != nil {
			return err
		}
		var inviteID uuid.UUID
		var relationship *string
		err = tx.QueryRow(ctx, `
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
				// The same answer as for a wrong code: whoever guesses codes must not
				// learn that this one exists.
				return domain.ErrInviteNotFound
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

// ReserveCodeAttempt saves that the user is about to try a code of a kind and
// returns the attempt, or a RateLimitError when the user has no attempts left
// (domain.CodeAttemptAllowed). The attempts of a user and kind are saved one
// at a time, so requests at the same time cannot pass the limit.
func (s *Store) ReserveCodeAttempt(ctx context.Context, userID uuid.UUID, kind string, now time.Time) (int64, error) {
	var id int64
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		if _, err := tx.Exec(ctx, `SELECT pg_advisory_xact_lock(hashtextextended($1, 0))`, userID.String()+":"+kind); err != nil {
			return err
		}
		// Counted in a second statement, which sees the attempts saved while this
		// one waited for the lock.
		var n int
		var oldest *time.Time
		err := tx.QueryRow(ctx, `
			SELECT count(*), min(attempted_at) FROM failed_code_attempts
			 WHERE user_id = $1 AND code_kind = $2 AND attempted_at > $3`, userID, kind, now.Add(-domain.FailedCodeWindow)).Scan(&n, &oldest)
		if err != nil {
			return err
		}
		if err := domain.CodeAttemptAllowed(n, oldest, now); err != nil {
			return err
		}
		return tx.QueryRow(ctx, `
			INSERT INTO failed_code_attempts (user_id, code_kind, attempted_at) VALUES ($1, $2, $3) RETURNING id`, userID, kind, now).Scan(&id)
	})
	return id, err
}

// ForgetCodeAttempt takes back an attempt: its code was right.
func (s *Store) ForgetCodeAttempt(ctx context.Context, id int64) error {
	_, err := s.pool.Exec(ctx, `DELETE FROM failed_code_attempts WHERE id = $1`, id)
	return err
}

// --- The patient's care team (UC063–UC065, UC140) -----------------------------

const caregiverLinkColumns = `cl.id, cl.patient_id, cl.caregiver_user_id, u.full_name, cl.relationship, cl.permission_level,
	cl.status, cl.linked_at, cl.revoked_at, cl.revocation_reason`

func scanCaregiverLink(row pgx.Row) (domain.CaregiverLink, error) {
	var l domain.CaregiverLink
	err := row.Scan(&l.ID, &l.PatientID, &l.UserID, &l.FullName, &l.Relationship, &l.PermissionLevel,
		&l.Status, &l.LinkedAt, &l.RevokedAt, &l.RevocationReason)
	if errors.Is(err, pgx.ErrNoRows) {
		return l, domain.ErrNotFound
	}
	return l, err
}

const assignmentColumns = `a.id, a.patient_id, a.professional_id, h.user_id, u.full_name, ms.code, ms.label, h.institution,
	a.status, a.start_date, a.end_date`

const assignmentJoins = `
	  JOIN health_professionals h ON h.id = a.professional_id
	  JOIN users u ON u.id = h.user_id
	  JOIN medical_specialties ms ON ms.id = h.specialty_id`

func scanAssignment(row pgx.Row) (domain.ClinicianAssignment, error) {
	var a domain.ClinicianAssignment
	err := row.Scan(&a.ID, &a.PatientID, &a.ProfessionalID, &a.ProfessionalUserID, &a.FullName, &a.Specialty, &a.SpecialtyLabel,
		&a.Institution, &a.Status, &a.StartDate, &a.EndDate)
	if errors.Is(err, pgx.ErrNoRows) {
		return a, domain.ErrNotFound
	}
	return a, err
}

// CareTeam returns the patient's caregivers and clinicians: the active ones
// first, then the history. Caregivers whose account is being deleted are left out.
func (s *Store) CareTeam(ctx context.Context, patientID uuid.UUID) (domain.CareTeam, error) {
	rows, err := s.pool.Query(ctx, `
		SELECT `+caregiverLinkColumns+`
		  FROM caregiver_links cl
		  JOIN users u ON u.id = cl.caregiver_user_id AND u.deleted_at IS NULL
		 WHERE cl.patient_id = $1 AND cl.status IN ('active', 'revoked')
		 ORDER BY cl.status = 'active' DESC, COALESCE(cl.revoked_at, cl.linked_at) DESC, cl.id`, patientID)
	if err != nil {
		return domain.CareTeam{}, err
	}
	caregivers, err := pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.CaregiverLink, error) { return scanCaregiverLink(row) })
	if err != nil {
		return domain.CareTeam{}, err
	}
	rows, err = s.pool.Query(ctx, `
		SELECT `+assignmentColumns+` FROM patient_professional_assignments a`+assignmentJoins+`
		 WHERE a.patient_id = $1
		 ORDER BY a.status = 'active' DESC, a.start_date DESC, a.id`, patientID)
	if err != nil {
		return domain.CareTeam{}, err
	}
	clinicians, err := pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.ClinicianAssignment, error) { return scanAssignment(row) })
	if err != nil {
		return domain.CareTeam{}, err
	}
	return domain.CareTeam{Caregivers: caregivers, Clinicians: clinicians}, nil
}

// UpdateCaregiver changes the level or the relationship of an active link
// (UC063), and says whether the level changed, which it records as
// caregiver_level_changed. A caregiver who is deleting the account is not in
// the care team any more: ErrNotFound.
func (s *Store) UpdateCaregiver(ctx context.Context, patientID, linkID uuid.UUID, c domain.CaregiverChange, actor uuid.UUID, meta domain.RequestMeta) (domain.CaregiverLink, bool, error) {
	var out domain.CaregiverLink
	var levelChanged bool
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var status, level string
		err := tx.QueryRow(ctx, `
			SELECT cl.status, cl.permission_level FROM caregiver_links cl
			  JOIN users u ON u.id = cl.caregiver_user_id AND u.deleted_at IS NULL
			 WHERE cl.id = $1 AND cl.patient_id = $2 FOR UPDATE OF cl`, linkID, patientID).Scan(&status, &level)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrNotFound
		}
		if err != nil {
			return err
		}
		if status != domain.LinkActive {
			return domain.InvalidState("This caregiver no longer follows you. Send a new invite instead.")
		}
		levelChanged = c.PermissionLevel != nil && *c.PermissionLevel != level
		out, err = scanCaregiverLink(tx.QueryRow(ctx, `
			WITH changed AS (
			    UPDATE caregiver_links
			       SET permission_level = COALESCE($3, permission_level),
			           relationship = CASE WHEN $4 THEN $5 ELSE relationship END
			     WHERE id = $1 AND patient_id = $2
			     RETURNING *)
			SELECT `+caregiverLinkColumns+` FROM changed cl JOIN users u ON u.id = cl.caregiver_user_id`,
			linkID, patientID, c.PermissionLevel, c.SetRelationship, c.Relationship))
		if err != nil || !levelChanged {
			return err
		}
		return insertAudit(ctx, tx, audit{actor: &actor, patient: &patientID, operation: domain.AuditCaregiverLevelChanged, meta: meta})
	})
	return out, levelChanged, err
}

// RevokeCaregiver ends an active link at the patient's request (UC064) and
// records caregiver_revoked. It returns the caregiver, and false when the
// link had already ended. An invite accepted while this waited may have
// started the link again after now(): a link never ends before it starts.
func (s *Store) RevokeCaregiver(ctx context.Context, patientID, linkID uuid.UUID, reason *string, actor uuid.UUID, meta domain.RequestMeta) (uuid.UUID, bool, error) {
	var caregiver uuid.UUID
	var revoked bool
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var status string
		err := tx.QueryRow(ctx, `SELECT caregiver_user_id, status FROM caregiver_links WHERE id = $1 AND patient_id = $2 FOR UPDATE`,
			linkID, patientID).Scan(&caregiver, &status)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrNotFound
		}
		if err != nil || status == domain.LinkRevoked {
			return err
		}
		if _, err := tx.Exec(ctx, `
			UPDATE caregiver_links SET status = 'revoked', revoked_at = GREATEST(now(), linked_at), revocation_reason = $2
			 WHERE id = $1`,
			linkID, reason); err != nil {
			return err
		}
		revoked = true
		return insertAudit(ctx, tx, audit{actor: &actor, patient: &patientID, operation: domain.AuditCaregiverRevoked, meta: meta})
	})
	return caregiver, revoked, err
}

// LeaveCaregiving ends the caller's own active link (UC065) and records
// caregiver_revoked. It returns the patient and the patient's user.
func (s *Store) LeaveCaregiving(ctx context.Context, userID, linkID uuid.UUID, meta domain.RequestMeta) (uuid.UUID, uuid.UUID, error) {
	var patientID, patientUserID uuid.UUID
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		err := tx.QueryRow(ctx, `
			UPDATE caregiver_links cl
			   SET status = 'revoked', revoked_at = GREATEST(now(), cl.linked_at), revocation_reason = $3
			  FROM patients p
			 WHERE cl.id = $1 AND cl.caregiver_user_id = $2 AND cl.status = 'active' AND p.id = cl.patient_id
			RETURNING cl.patient_id, p.user_id`, linkID, userID, domain.ReasonCaregiverLeft).Scan(&patientID, &patientUserID)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrNotFound
		}
		if err != nil {
			return err
		}
		return insertAudit(ctx, tx, audit{actor: &userID, patient: &patientID, operation: domain.AuditCaregiverRevoked, meta: meta})
	})
	return patientID, patientUserID, err
}

// EndAssignment ends an active follow-up at the request of its patient, its
// clinician or a platform admin (UC140): the future consultations are
// cancelled, and the follow-up is completed or transferred with today as its
// end. It records follow_up_ended. Anyone else gets ErrNotFound.
func (s *Store) EndAssignment(ctx context.Context, a domain.Account, assignmentID uuid.UUID, transfer bool, today time.Time, meta domain.RequestMeta) (domain.EndedFollowUp, error) {
	var out domain.EndedFollowUp
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var status string
		err := tx.QueryRow(ctx, `
			SELECT a.status, a.patient_id, p.user_id, h.user_id
			  FROM patient_professional_assignments a
			  JOIN patients p ON p.id = a.patient_id AND p.deleted_at IS NULL
			  JOIN health_professionals h ON h.id = a.professional_id
			 WHERE a.id = $1 FOR UPDATE OF a`, assignmentID).
			Scan(&status, &out.PatientID, &out.PatientUserID, &out.ProfessionalUserID)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrNotFound
		}
		if err != nil {
			return err
		}
		if a.ID != out.PatientUserID && a.ID != out.ProfessionalUserID && !a.HasRole(domain.RoleAdmin) {
			return domain.ErrNotFound
		}
		if status != domain.AssignmentActive {
			return domain.InvalidState("This follow-up has already ended.")
		}
		if _, err := tx.Exec(ctx, `
			UPDATE teleconsultations SET status = 'cancelled'
			 WHERE assignment_id = $1 AND status = 'scheduled' AND scheduled_at > now()`, assignmentID); err != nil {
			return err
		}
		end := domain.AssignmentCompleted
		if transfer {
			end = domain.AssignmentTransferred
		}
		if _, err := tx.Exec(ctx, `
			UPDATE patient_professional_assignments SET status = $2, end_date = GREATEST(start_date, $3::date) WHERE id = $1`,
			assignmentID, end, today); err != nil {
			return err
		}
		return insertAudit(ctx, tx, audit{actor: &a.ID, patient: &out.PatientID, operation: domain.AuditFollowUpEnded, meta: meta})
	})
	return out, err
}
