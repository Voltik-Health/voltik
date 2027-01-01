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

// Messages and teleconsultations (DVT-89). The API calls a conversation by
// the id of its follow-up: there is one per follow-up, created with the first
// message.

// The follow-up a as user $1 sees it. The patient keeps the history of the
// ones that ended; the clinician sees only the active ones (ADR 0011).
const (
	followUpColumns = `a.id, CASE WHEN p.user_id = $1 THEN 'patient' ELSE 'professional' END, a.status = 'active',
	p.id, pu.full_name, h.id, hu.full_name, ms.label, CASE WHEN p.user_id = $1 THEN h.user_id ELSE p.user_id END`
	followUpJoins = `
	  JOIN patients p ON p.id = a.patient_id AND p.deleted_at IS NULL
	  JOIN users pu ON pu.id = p.user_id
	  JOIN health_professionals h ON h.id = a.professional_id
	  JOIN users hu ON hu.id = h.user_id
	  JOIN medical_specialties ms ON ms.id = h.specialty_id`
	followUpOfUser = `(p.user_id = $1 OR (h.user_id = $1 AND h.deleted_at IS NULL AND a.status = 'active'))`
)

func followUpFields(f *domain.FollowUp) []any {
	return []any{&f.ID, &f.Role, &f.Active, &f.PatientID, &f.PatientName, &f.ProfessionalID, &f.ProfessionalName, &f.SpecialtyLabel, &f.OtherUserID}
}

// keepActive locks the follow-up until the transaction ends, so nothing is
// written in it after it ended (EndAssignment).
const keepActive = ` FOR SHARE OF a`

// openFollowUp reads the follow-up as the user sees it, or ErrNotFound. The
// lock is keepActive or nothing.
func openFollowUp(ctx context.Context, tx pgx.Tx, userID, id uuid.UUID, lock string) (domain.FollowUp, error) {
	var f domain.FollowUp
	err := tx.QueryRow(ctx, `SELECT `+followUpColumns+` FROM patient_professional_assignments a`+followUpJoins+`
		 WHERE a.id = $2 AND `+followUpOfUser+lock, userID, id).Scan(followUpFields(&f)...)
	if errors.Is(err, pgx.ErrNoRows) {
		return f, domain.ErrNotFound
	}
	return f, err
}

// --- Messages ----------------------------------------------------------------

const (
	messageColumns = `m.id, m.sender_role, m.body, m.attachment_type, m.sent_at, m.read_at, r.id, r.start_date, r.end_date`
	messageReport  = ` LEFT JOIN clinical_reports r ON r.id = m.attached_report_id AND r.deleted_at IS NULL`
	// The conversation of follow-up $1.
	conversationID = `(SELECT id FROM chat_conversations WHERE assignment_id = $1 AND channel_type = 'patient_doctor')`
)

// scanMessage reads messageColumns after the columns of first. The message is
// nil when a LEFT JOIN found none.
func scanMessage(row pgx.Row, first ...any) (*domain.Message, error) {
	var id, reportID *uuid.UUID
	var sender, body, attachment *string
	var sentAt, readAt, start, end *time.Time
	if err := row.Scan(append(first, &id, &sender, &body, &attachment, &sentAt, &readAt, &reportID, &start, &end)...); err != nil || id == nil {
		return nil, err
	}
	m := &domain.Message{ID: *id, SenderRole: *sender, Body: *body, AttachmentType: *attachment, SentAt: *sentAt, ReadAt: readAt}
	if reportID != nil {
		m.Report = &domain.AttachedReport{ID: *reportID, StartDate: *start, EndDate: *end}
	}
	return m, nil
}

// ListConversations returns the conversations of the user, the most recent
// message first. For the clinician, it records conversation_view for every
// patient whose last message it returns.
func (s *Store) ListConversations(ctx context.Context, userID uuid.UUID, meta domain.RequestMeta) ([]domain.Conversation, error) {
	var out []domain.Conversation
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		rows, err := tx.Query(ctx, `
			SELECT `+followUpColumns+`,
			       (SELECT count(*) FROM chat_messages u
			         WHERE u.conversation_id = c.id AND u.deleted_at IS NULL AND u.read_at IS NULL
			           AND u.sender_role <> CASE WHEN p.user_id = $1 THEN 'patient' ELSE 'professional' END)::int,
			       `+messageColumns+`
			  FROM patient_professional_assignments a`+followUpJoins+`
			  LEFT JOIN chat_conversations c ON c.assignment_id = a.id AND c.channel_type = 'patient_doctor'
			  LEFT JOIN LATERAL (SELECT * FROM chat_messages l WHERE l.conversation_id = c.id AND l.deleted_at IS NULL
			                      ORDER BY l.sent_at DESC, l.id DESC LIMIT 1) m ON true`+messageReport+`
			 WHERE `+followUpOfUser+` AND (a.status = 'active' OR m.id IS NOT NULL)
			 ORDER BY m.sent_at DESC NULLS LAST, a.start_date DESC, a.id`, userID)
		if err != nil {
			return err
		}
		out, err = pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.Conversation, error) {
			var c domain.Conversation
			var err error
			c.LastMessage, err = scanMessage(row, append(followUpFields(&c.FollowUp), &c.Unread)...)
			return c, err
		})
		if err != nil {
			return err
		}
		var read []uuid.UUID
		for _, c := range out {
			if c.Role == domain.SideProfessional && c.LastMessage != nil {
				read = append(read, c.PatientID)
			}
		}
		return insertReads(ctx, tx, userID, read, domain.AuditConversationView, meta)
	})
	return out, err
}

// ListMessages returns the messages after one of them (from the first when
// nil), the oldest first. For the clinician, it records conversation_view.
func (s *Store) ListMessages(ctx context.Context, userID, id uuid.UUID, after *uuid.UUID, meta domain.RequestMeta) (domain.MessagePage, error) {
	var page domain.MessagePage
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		f, err := openFollowUp(ctx, tx, userID, id, "")
		if err != nil {
			return err
		}
		if f.Role == domain.SideProfessional {
			if err := insertAudit(ctx, tx, audit{actor: &userID, patient: &f.PatientID, operation: domain.AuditConversationView, meta: meta}); err != nil {
				return err
			}
		}
		var afterAt *time.Time
		if after != nil {
			err := tx.QueryRow(ctx, `SELECT sent_at FROM chat_messages WHERE id = $2 AND conversation_id = `+conversationID, id, *after).Scan(&afterAt)
			if errors.Is(err, pgx.ErrNoRows) {
				return domain.Invalid("after", "is not a message of this conversation")
			}
			if err != nil {
				return err
			}
		}
		rows, err := tx.Query(ctx, `SELECT `+messageColumns+` FROM chat_messages m`+messageReport+`
			 WHERE m.conversation_id = `+conversationID+` AND m.deleted_at IS NULL
			   AND ($2::timestamptz IS NULL OR (m.sent_at, m.id) > ($2, $3))
			 ORDER BY m.sent_at, m.id LIMIT $4`, id, afterAt, after, domain.MessagePageSize+1)
		if err != nil {
			return err
		}
		page.Items, err = pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.Message, error) {
			m, err := scanMessage(row)
			if err != nil {
				return domain.Message{}, err
			}
			return *m, nil
		})
		if err != nil {
			return err
		}
		if len(page.Items) > domain.MessagePageSize {
			page.Items, page.HasMore = page.Items[:domain.MessagePageSize], true
		}
		return tx.QueryRow(ctx, `SELECT max(sent_at) FROM chat_messages
			 WHERE conversation_id = `+conversationID+` AND sender_role = $2 AND read_at IS NOT NULL`, id, f.Role).Scan(&page.ReadUpTo)
	})
	return page, err
}

// SendMessage adds a message to the conversation, which it creates with the
// first one, and returns the user on the other side. A report of another
// patient is a validation error.
func (s *Store) SendMessage(ctx context.Context, userID, id uuid.UUID, body string, reportID *uuid.UUID) (domain.Message, uuid.UUID, error) {
	var sent *domain.Message
	var other uuid.UUID
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		f, err := openFollowUp(ctx, tx, userID, id, keepActive)
		if err != nil {
			return err
		}
		if !f.Active {
			return domain.InvalidState("This follow-up has ended.")
		}
		other = f.OtherUserID
		attachment := domain.AttachmentNone
		if reportID != nil {
			attachment = domain.AttachmentReport
			var own bool
			if err := tx.QueryRow(ctx, `SELECT EXISTS (SELECT 1 FROM clinical_reports WHERE id = $1 AND patient_id = $2 AND deleted_at IS NULL)`,
				*reportID, f.PatientID).Scan(&own); err != nil {
				return err
			}
			if !own {
				return domain.Invalid("attached_report_id", "is not a report of this patient")
			}
		}
		// The conversation stays locked and the time is read after the lock, so
		// messages show up in the order of sent_at and "after" never skips one.
		var conversation uuid.UUID
		if err := tx.QueryRow(ctx, `
			INSERT INTO chat_conversations (channel_type, assignment_id) VALUES ('patient_doctor', $1)
			ON CONFLICT ON CONSTRAINT uq_chat_channel DO UPDATE SET updated_at = now()
			RETURNING id`, id).Scan(&conversation); err != nil {
			return err
		}
		// After the lock, so messages sent at the same time are counted.
		var recent int
		if err := tx.QueryRow(ctx, `
			SELECT count(*) FROM chat_messages
			 WHERE conversation_id = $1 AND sender_role = $2 AND sent_at > clock_timestamp() - interval '1 minute'`, conversation, f.Role).Scan(&recent); err != nil {
			return err
		}
		if recent >= domain.MaxMessagesPerMinute {
			return domain.RateLimited("At most 20 messages can be sent in a minute.", time.Minute)
		}
		sent, err = scanMessage(tx.QueryRow(ctx, `
			WITH m AS (
			    INSERT INTO chat_messages (conversation_id, sender_role, body, attachment_type, attached_report_id, sent_at)
			    VALUES ($1, $2, $3, $4, $5, clock_timestamp())
			    RETURNING *)
			SELECT `+messageColumns+` FROM m`+messageReport, conversation, f.Role, body, attachment, reportID))
		return err
	})
	if err != nil {
		return domain.Message{}, uuid.Nil, err
	}
	return *sent, other, nil
}

// MarkConversationRead marks what the other side sent as read.
func (s *Store) MarkConversationRead(ctx context.Context, userID, id uuid.UUID) error {
	return database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		f, err := openFollowUp(ctx, tx, userID, id, "")
		if err != nil {
			return err
		}
		_, err = tx.Exec(ctx, `
			UPDATE chat_messages SET read_at = GREATEST(clock_timestamp(), sent_at)
			 WHERE conversation_id = `+conversationID+` AND sender_role <> $2 AND read_at IS NULL`, id, f.Role)
		return err
	})
}

// --- Teleconsultations --------------------------------------------------------

const teleconsultationColumns = followUpColumns + `, t.id, t.scheduled_at, t.duration_minutes, t.consultation_type, t.status, t.webrtc_room_token, t.clinical_notes`

const teleconsultationsOfUser = ` FROM teleconsultations t
	  JOIN patient_professional_assignments a ON a.id = t.assignment_id` + followUpJoins + `
	 WHERE ` + followUpOfUser

func scanTeleconsultation(row pgx.Row) (domain.Teleconsultation, error) {
	var t domain.Teleconsultation
	err := row.Scan(append(followUpFields(&t.FollowUp), &t.ID, &t.ScheduledAt, &t.DurationMinutes, &t.Type, &t.Status, &t.RoomToken, &t.ClinicalNotes)...)
	if errors.Is(err, pgx.ErrNoRows) {
		return t, domain.ErrNotFound
	}
	return t, err
}

// activeFollowUp is the id of the patient's active follow-up with the
// clinician, locked (keepActive), or ErrNotFound.
func activeFollowUp(ctx context.Context, tx pgx.Tx, patientID, professionalID uuid.UUID) (uuid.UUID, error) {
	var id uuid.UUID
	err := tx.QueryRow(ctx, `
		SELECT a.id FROM patient_professional_assignments a
		  JOIN health_professionals h ON h.id = a.professional_id AND h.deleted_at IS NULL
		 WHERE a.patient_id = $1 AND a.professional_id = $2 AND a.status = 'active'`+keepActive, patientID, professionalID).Scan(&id)
	if errors.Is(err, pgx.ErrNoRows) {
		return id, domain.ErrNotFound
	}
	return id, err
}

// FreeSlots returns the slots in which neither the patient nor the clinician
// has a consultation. Without an active follow-up, ErrNotFound.
func (s *Store) FreeSlots(ctx context.Context, patientID, professionalID uuid.UUID, slots []time.Time) ([]time.Time, error) {
	var free []time.Time
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		if _, err := activeFollowUp(ctx, tx, patientID, professionalID); err != nil {
			return err
		}
		rows, err := tx.Query(ctx, `
			SELECT slot FROM unnest($3::timestamptz[]) AS slot
			 WHERE NOT EXISTS (
			       SELECT 1 FROM teleconsultations t JOIN patient_professional_assignments a ON a.id = t.assignment_id
			        WHERE t.status IN ('scheduled', 'in_progress') AND (a.patient_id = $1 OR a.professional_id = $2)
			          AND consultation_period(t.scheduled_at, t.duration_minutes) && consultation_period(slot, $4))
			 ORDER BY slot`, patientID, professionalID, slots, domain.ConsultationMinutes)
		if err != nil {
			return err
		}
		free, err = pgx.CollectRows(rows, pgx.RowTo[time.Time])
		return err
	})
	return free, err
}

// BookTeleconsultation books the slot for the patient. The trigger
// verify_teleconsultation_no_overlap lets only one of two bookings at the
// same time through; the other is ErrSlotTaken. A patient with too many
// consultations to come gets ErrConsultationLimitReached.
func (s *Store) BookTeleconsultation(ctx context.Context, userID, patientID, professionalID uuid.UUID, at time.Time, roomToken string) (domain.Teleconsultation, error) {
	var out domain.Teleconsultation
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		followUp, err := activeFollowUp(ctx, tx, patientID, professionalID)
		if err != nil {
			return err
		}
		var id uuid.UUID
		err = tx.QueryRow(ctx, `
			INSERT INTO teleconsultations (assignment_id, scheduled_at, duration_minutes, consultation_type, status, webrtc_room_token)
			VALUES ($1, $2, $3, 'video', 'scheduled', $4) RETURNING id`, followUp, at, domain.ConsultationMinutes, roomToken).Scan(&id)
		if database.IsCheckViolation(err, "slot_taken") {
			return domain.ErrSlotTaken
		}
		if err != nil {
			return err
		}
		// The trigger locked the patient, so bookings at the same time are counted.
		var upcoming int
		if err := tx.QueryRow(ctx, `
			SELECT count(*) FROM teleconsultations t JOIN patient_professional_assignments a ON a.id = t.assignment_id
			 WHERE a.patient_id = $1 AND t.status = 'scheduled' AND t.scheduled_at > now()`, patientID).Scan(&upcoming); err != nil {
			return err
		}
		if upcoming > domain.MaxUpcomingConsultations {
			return domain.ErrConsultationLimitReached
		}
		out, err = scanTeleconsultation(tx.QueryRow(ctx, `SELECT `+teleconsultationColumns+teleconsultationsOfUser+` AND t.id = $2`, userID, id))
		return err
	})
	return out, err
}

// ListTeleconsultations returns the consultations of the user that start in
// [from, to), either of which may be nil. For the clinician, it records
// teleconsultation_view for every patient it returns.
func (s *Store) ListTeleconsultations(ctx context.Context, userID uuid.UUID, from, to *time.Time, meta domain.RequestMeta) ([]domain.Teleconsultation, error) {
	var out []domain.Teleconsultation
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		rows, err := tx.Query(ctx, `SELECT `+teleconsultationColumns+teleconsultationsOfUser+`
			   AND ($2::timestamptz IS NULL OR t.scheduled_at >= $2) AND ($3::timestamptz IS NULL OR t.scheduled_at < $3)
			 ORDER BY t.scheduled_at, t.id`, userID, from, to)
		if err != nil {
			return err
		}
		out, err = pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.Teleconsultation, error) { return scanTeleconsultation(row) })
		if err != nil {
			return err
		}
		var read []uuid.UUID
		for _, t := range out {
			if t.FollowUp.Role == domain.SideProfessional {
				read = append(read, t.FollowUp.PatientID)
			}
		}
		return insertReads(ctx, tx, userID, read, domain.AuditTeleconsultationView, meta)
	})
	return out, err
}

// UpdateTeleconsultation saves the state and the notes that apply leaves in
// the consultation. For the clinician, it records teleconsultation_view, and
// clinical_notes_change when the notes changed.
func (s *Store) UpdateTeleconsultation(ctx context.Context, userID, id uuid.UUID, apply func(*domain.Teleconsultation) error, meta domain.RequestMeta) (domain.Teleconsultation, error) {
	var out domain.Teleconsultation
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		t, err := scanTeleconsultation(tx.QueryRow(ctx, `SELECT `+teleconsultationColumns+teleconsultationsOfUser+` AND t.id = $2 FOR UPDATE OF t`, userID, id))
		if err != nil {
			return err
		}
		out = t
		if err := apply(&out); err != nil {
			return err
		}
		if _, err := tx.Exec(ctx, `UPDATE teleconsultations SET status = $2, clinical_notes = $3 WHERE id = $1`, id, out.Status, out.ClinicalNotes); err != nil {
			return err
		}
		if t.FollowUp.Role != domain.SideProfessional {
			return nil
		}
		operations := []string{domain.AuditTeleconsultationView}
		if valueOrEmpty(t.ClinicalNotes) != valueOrEmpty(out.ClinicalNotes) {
			operations = append(operations, domain.AuditClinicalNotesChange)
		}
		for _, op := range operations {
			if err := insertAudit(ctx, tx, audit{actor: &userID, patient: &t.FollowUp.PatientID, operation: op, meta: meta}); err != nil {
				return err
			}
		}
		return nil
	})
	return out, err
}

func valueOrEmpty(s *string) string {
	if s == nil {
		return ""
	}
	return *s
}
