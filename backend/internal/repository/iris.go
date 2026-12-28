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

// KnownNames are the names of the patient's emergency contacts, caregivers and
// clinicians, past ones included. Iris takes them out of the questions.
func (s *Store) KnownNames(ctx context.Context, patientID uuid.UUID) ([]string, error) {
	rows, err := s.pool.Query(ctx, `
		SELECT full_name FROM emergency_contacts WHERE patient_id = $1
		UNION SELECT u.full_name FROM caregiver_links cl JOIN users u ON u.id = cl.caregiver_user_id
		       WHERE cl.patient_id = $1
		UNION SELECT u.full_name FROM patients me JOIN caregiver_links cl ON cl.caregiver_user_id = me.user_id
		        JOIN patients p ON p.id = cl.patient_id JOIN users u ON u.id = p.user_id
		       WHERE me.id = $1
		UNION SELECT u.full_name FROM patient_professional_assignments ppa
		        JOIN health_professionals hp ON hp.id = ppa.professional_id JOIN users u ON u.id = hp.user_id
		       WHERE ppa.patient_id = $1`, patientID)
	if err != nil {
		return nil, err
	}
	return pgx.CollectRows(rows, pgx.RowTo[string])
}

// NextPatientConsultation is the patient's next scheduled consultation, or nil.
func (s *Store) NextPatientConsultation(ctx context.Context, patientID uuid.UUID, now time.Time) (*time.Time, error) {
	var next *time.Time
	err := s.pool.QueryRow(ctx, `
		SELECT min(t.scheduled_at) FROM teleconsultations t
		  JOIN patient_professional_assignments ppa ON ppa.id = t.assignment_id
		 WHERE ppa.patient_id = $1 AND t.status = 'scheduled' AND t.scheduled_at > $2`, patientID, now).Scan(&next)
	return next, err
}

// SaveIrisMessage stores a question with its answer, in the patient's
// conversation with Iris. The apps show a single one, so the first question
// creates it.
func (s *Store) SaveIrisMessage(ctx context.Context, m domain.IrisMessage) (domain.IrisMessage, error) {
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		if err := lockPatient(ctx, tx, m.PatientID); err != nil {
			return err
		}
		var conversation uuid.UUID
		err := tx.QueryRow(ctx, `SELECT id FROM iris_conversations WHERE patient_id = $1
			 ORDER BY created_at DESC, id DESC LIMIT 1`, m.PatientID).Scan(&conversation)
		if errors.Is(err, pgx.ErrNoRows) {
			err = tx.QueryRow(ctx, `INSERT INTO iris_conversations (patient_id) VALUES ($1) RETURNING id`, m.PatientID).Scan(&conversation)
		}
		if err != nil {
			return err
		}
		return tx.QueryRow(ctx, `
			INSERT INTO iris_chat_interactions (conversation_id, user_question, iris_answer, clinical_context_snapshot,
			                                    llm_model_version, safety_guardrail_triggered)
			VALUES ($1, $2, $3, $4, left($5, 50), $6) RETURNING id, created_at`,
			conversation, m.Question, m.Answer, m.Snapshot, m.ModelVersion, m.GuardrailTriggered).Scan(&m.ID, &m.CreatedAt)
	})
	return m, err
}

// RateIrisMessage saves how the patient rated one of their answers.
func (s *Store) RateIrisMessage(ctx context.Context, patientID, id uuid.UUID, rating string) error {
	tag, err := s.pool.Exec(ctx, `
		UPDATE iris_chat_interactions i SET user_rating = $3 FROM iris_conversations c
		 WHERE i.id = $1 AND c.id = i.conversation_id AND c.patient_id = $2`, id, patientID, rating)
	if err == nil && tag.RowsAffected() == 0 {
		return domain.ErrNotFound
	}
	return err
}

// ClaimIrisInsight returns the tip of the day, or claimed when there is none
// and the caller is the one to ask for it. A claim that brought no tip can be
// taken again after an hour.
func (s *Store) ClaimIrisInsight(ctx context.Context, patientID uuid.UUID, day, now time.Time) (insight *string, claimed bool, err error) {
	tag, err := s.pool.Exec(ctx, `
		INSERT INTO iris_daily_insights AS i (patient_id, insight_date, requested_at) VALUES ($1, $2, $3)
		ON CONFLICT (patient_id) DO UPDATE SET insight_date = $2, insight = NULL, requested_at = $3
		 WHERE i.insight_date < $2 OR (i.insight IS NULL AND i.requested_at <= $3::timestamptz - interval '1 hour')`,
		patientID, day, now)
	if err != nil || tag.RowsAffected() == 1 {
		return nil, err == nil, err
	}
	err = s.pool.QueryRow(ctx, `SELECT insight FROM iris_daily_insights WHERE patient_id = $1 AND insight_date = $2`,
		patientID, day).Scan(&insight)
	if errors.Is(err, pgx.ErrNoRows) {
		return nil, false, nil
	}
	return insight, false, err
}

// SaveIrisInsight fills the tip of a day that was claimed.
func (s *Store) SaveIrisInsight(ctx context.Context, patientID uuid.UUID, day time.Time, insight string) error {
	_, err := s.pool.Exec(ctx, `UPDATE iris_daily_insights SET insight = $3 WHERE patient_id = $1 AND insight_date = $2`,
		patientID, day, insight)
	return err
}
