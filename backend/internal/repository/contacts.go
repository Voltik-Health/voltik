package repository

import (
	"context"
	"errors"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"

	"github.com/voltik/voltik/backend/internal/database"
	"github.com/voltik/voltik/backend/internal/domain"
)

// Emergency contacts (UC050–UC053). Every change locks the patient's row, so
// two requests never number the contacts at the same time; the unique
// priority is checked at commit (uq_emergency_contact_priority).

const contactColumns = `id, patient_id, full_name, relationship, phone, call_priority, notify_by_sms, created_at, updated_at`

func scanContact(row pgx.Row) (domain.EmergencyContact, error) {
	var c domain.EmergencyContact
	err := row.Scan(&c.ID, &c.PatientID, &c.FullName, &c.Relationship, &c.Phone, &c.CallPriority, &c.NotifyBySMS,
		&c.CreatedAt, &c.UpdatedAt)
	if errors.Is(err, pgx.ErrNoRows) {
		return c, domain.ErrNotFound
	}
	return c, err
}

func listContacts(ctx context.Context, q querier, patientID uuid.UUID) ([]domain.EmergencyContact, error) {
	rows, err := q.Query(ctx, `SELECT `+contactColumns+` FROM emergency_contacts
		 WHERE patient_id = $1 ORDER BY call_priority, created_at, id`, patientID)
	if err != nil {
		return nil, err
	}
	return pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.EmergencyContact, error) { return scanContact(row) })
}

// ListEmergencyContacts returns the patient's contacts by priority.
func (s *Store) ListEmergencyContacts(ctx context.Context, patientID uuid.UUID) ([]domain.EmergencyContact, error) {
	return listContacts(ctx, s.pool, patientID)
}

// lockPatientName locks the live patient's row and returns the patient's
// name, which the notice text carries.
func lockPatientName(ctx context.Context, tx pgx.Tx, patientID uuid.UUID) (string, error) {
	var name string
	err := tx.QueryRow(ctx, `
		SELECT u.full_name FROM patients p JOIN users u ON u.id = p.user_id
		 WHERE p.id = $1 AND p.deleted_at IS NULL FOR NO KEY UPDATE OF p`, patientID).Scan(&name)
	if errors.Is(err, pgx.ErrNoRows) {
		return "", domain.ErrPatientProfileNotFound
	}
	return name, err
}

// queueNotice queues the text that tells a contact who added them, within
// the limits of domain.NoticeAllowed: beyond them the contact gets no notice.
// It replaces a notice to the contact that nobody tried to send yet. It goes
// out through the SMS outbox, which drops it if the contact is removed, turns
// the texts off or changes number before it is sent. The patient's row is
// locked, so two requests never count the notices at the same time.
func queueNotice(ctx context.Context, tx pgx.Tx, c domain.EmergencyContact, patientName string) error {
	if err := dropUntriedNotice(ctx, tx, c.ID); err != nil {
		return err
	}
	// A failed notice cost nothing, and one whose contact is gone will not be sent.
	var sent, toNumber int
	err := tx.QueryRow(ctx, `
		SELECT count(*), count(*) FILTER (WHERE phone = $2) FROM sms_messages
		 WHERE patient_id = $1 AND created_at > now() - make_interval(secs => $3)
		   AND (status IN ('sent', 'delivered') OR (status = 'pending' AND emergency_contact_id IS NOT NULL))`,
		c.PatientID, c.Phone, domain.NoticeWindow.Seconds()).Scan(&sent, &toNumber)
	if err != nil || !domain.NoticeAllowed(sent, toNumber) {
		return err
	}
	_, err = tx.Exec(ctx, `
		INSERT INTO sms_messages (purpose, patient_id, emergency_contact_id, phone, body)
		VALUES ('contact_notice', $1, $2, $3, $4)`, c.PatientID, c.ID, c.Phone, domain.ContactNoticeText(patientName))
	return err
}

// dropUntriedNotice deletes the notice to the contact that is still waiting
// for its first try.
func dropUntriedNotice(ctx context.Context, tx pgx.Tx, contactID uuid.UUID) error {
	_, err := tx.Exec(ctx, `
		DELETE FROM sms_messages
		 WHERE emergency_contact_id = $1 AND purpose = 'contact_notice' AND status = 'pending' AND attempts = 0`, contactID)
	return err
}

// contactError is the error of saving a contact whose number another contact
// of the patient has.
func contactError(err error) error {
	if database.IsUniqueViolation(err, "uq_emergency_contact_phone") {
		return domain.ErrContactPhoneExists
	}
	return err
}

// CreateEmergencyContact adds the contact at the end of the list (UC050) and,
// when it gets texts, queues the notice.
func (s *Store) CreateEmergencyContact(ctx context.Context, c domain.EmergencyContact) (domain.EmergencyContact, error) {
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		name, err := lockPatientName(ctx, tx, c.PatientID)
		if err != nil {
			return err
		}
		var count, last int
		if err := tx.QueryRow(ctx, `SELECT count(*), COALESCE(max(call_priority), 0) FROM emergency_contacts WHERE patient_id = $1`,
			c.PatientID).Scan(&count, &last); err != nil {
			return err
		}
		if count >= domain.MaxEmergencyContacts {
			return domain.ErrContactLimitReached
		}
		c, err = scanContact(tx.QueryRow(ctx, `
			INSERT INTO emergency_contacts (patient_id, full_name, relationship, phone, call_priority, notify_by_sms)
			VALUES ($1, $2, $3, $4, $5, $6) RETURNING `+contactColumns,
			c.PatientID, c.FullName, c.Relationship, c.Phone, last+1, c.NotifyBySMS))
		if err != nil || !c.NotifyBySMS {
			return contactError(err)
		}
		return queueNotice(ctx, tx, c, name)
	})
	return c, err
}

// UpdateEmergencyContact changes a contact (UC051): apply changes and checks
// it. A new number, or texts turned on, queues the notice again.
func (s *Store) UpdateEmergencyContact(ctx context.Context, patientID, contactID uuid.UUID, apply func(*domain.EmergencyContact) error) (domain.EmergencyContact, error) {
	var c domain.EmergencyContact
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		name, err := lockPatientName(ctx, tx, patientID)
		if err != nil {
			return err
		}
		before, err := scanContact(tx.QueryRow(ctx, `SELECT `+contactColumns+` FROM emergency_contacts
			 WHERE id = $1 AND patient_id = $2`, contactID, patientID))
		if err != nil {
			return err
		}
		c = before
		if err := apply(&c); err != nil {
			return err
		}
		c, err = scanContact(tx.QueryRow(ctx, `
			UPDATE emergency_contacts SET full_name = $2, relationship = $3, phone = $4, notify_by_sms = $5
			 WHERE id = $1 RETURNING `+contactColumns,
			contactID, c.FullName, c.Relationship, c.Phone, c.NotifyBySMS))
		if err != nil || !domain.NeedsNotice(before, c) {
			return contactError(err)
		}
		return queueNotice(ctx, tx, c, name)
	})
	return c, err
}

// DeleteEmergencyContact removes a contact; the ones after it move up, so the
// priorities stay 1, 2, 3... (UC052). Its notice is dropped if it was not
// tried yet; other texts already queued for it lose their contact (ON DELETE
// SET NULL).
func (s *Store) DeleteEmergencyContact(ctx context.Context, patientID, contactID uuid.UUID) error {
	return database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		if _, err := lockPatientName(ctx, tx, patientID); err != nil {
			return err
		}
		if err := dropUntriedNotice(ctx, tx, contactID); err != nil {
			return err
		}
		var priority int
		err := tx.QueryRow(ctx, `DELETE FROM emergency_contacts WHERE id = $1 AND patient_id = $2 RETURNING call_priority`,
			contactID, patientID).Scan(&priority)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrNotFound
		}
		if err != nil {
			return err
		}
		_, err = tx.Exec(ctx, `
			UPDATE emergency_contacts SET call_priority = call_priority - 1
			 WHERE patient_id = $1 AND call_priority > $2`, patientID, priority)
		return err
	})
}

// ReorderEmergencyContacts gives the contacts the priorities of their place
// in ids (UC053). ids must be exactly the patient's contacts: a list from
// before a contact was added or removed is ErrListOutdated.
func (s *Store) ReorderEmergencyContacts(ctx context.Context, patientID uuid.UUID, ids []uuid.UUID) ([]domain.EmergencyContact, error) {
	var out []domain.EmergencyContact
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		if _, err := lockPatientName(ctx, tx, patientID); err != nil {
			return err
		}
		var matches bool
		if err := tx.QueryRow(ctx, `
			SELECT (SELECT count(*) FROM emergency_contacts WHERE patient_id = $1) = cardinality($2::uuid[])
			   AND NOT EXISTS (SELECT 1 FROM unnest($2::uuid[]) AS o (id)
			                    WHERE NOT EXISTS (SELECT 1 FROM emergency_contacts e WHERE e.id = o.id AND e.patient_id = $1))`,
			patientID, ids).Scan(&matches); err != nil {
			return err
		}
		if !matches {
			return domain.ErrListOutdated
		}
		if _, err := tx.Exec(ctx, `
			UPDATE emergency_contacts e SET call_priority = o.position
			  FROM unnest($2::uuid[]) WITH ORDINALITY AS o (id, position)
			 WHERE e.id = o.id AND e.patient_id = $1 AND e.call_priority <> o.position`, patientID, ids); err != nil {
			return err
		}
		var err error
		out, err = listContacts(ctx, tx, patientID)
		return err
	})
	return out, err
}
