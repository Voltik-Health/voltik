package repository

import (
	"context"
	"errors"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgconn"

	"github.com/voltik/voltik/backend/internal/database"
	"github.com/voltik/voltik/backend/internal/domain"
)

// querier is a pool or a transaction.
type querier interface {
	Query(ctx context.Context, sql string, args ...any) (pgx.Rows, error)
	QueryRow(ctx context.Context, sql string, args ...any) pgx.Row
	Exec(ctx context.Context, sql string, args ...any) (pgconn.CommandTag, error)
}

// The patient of an alert comes from its source (000002; each alert has
// exactly one). Since 000005 a trigger also copies it to alerts.patient_id,
// which the alert history uses.
const alertSources = `
	  LEFT JOIN glucose_readings gr ON gr.id = a.source_reading_id
	  LEFT JOIN glucose_predictions gp ON gp.id = a.source_prediction_id
	  LEFT JOIN devices dv ON dv.id = a.device_id`

const alertPatient = `COALESCE(gr.patient_id, gp.patient_id, dv.patient_id)`

const alertColumns = `a.id, ` + alertPatient + `, a.alert_type, a.severity, a.title, a.message,
	       a.iris_suggested_action, a.triggered_at, a.ack_status, a.acknowledged_at, a.resolution_notes,
	       a.source_reading_id, a.source_prediction_id, a.device_id, COALESCE(gr.value_mg_dl, gp.predicted_mg_dl), a.created_at`

const alertSelect = `SELECT ` + alertColumns + ` FROM alerts a` + alertSources

// accessOf is what the user ($user) may see of the alerts of patient p: the
// patient sees everything, a caregiver what their active link allows, and
// anyone else nothing (NULL). An account waiting for deletion ends the access
// at once, the patient's as well as the caregiver's. Everything that shows,
// changes or sends an alert to a person uses this rule. It needs "patients p"
// in the FROM clause.
func accessOf(user string) string {
	return `CASE WHEN p.deleted_at IS NOT NULL THEN NULL
	             WHEN p.user_id = ` + user + ` THEN 'patient'
	             ELSE (SELECT cl.permission_level FROM caregiver_links cl
	                     JOIN users cu ON cu.id = cl.caregiver_user_id AND cu.deleted_at IS NULL AND cu.account_status = 'active'
	                    WHERE cl.patient_id = p.id AND cl.caregiver_user_id = ` + user + ` AND cl.status = 'active') END`
}

// alertFields are the fields of alertColumns.
func alertFields(a *domain.Alert) []any {
	return []any{&a.ID, &a.PatientID, &a.Type, &a.Severity, &a.Title, &a.Message, &a.IrisSuggestedAction,
		&a.TriggeredAt, &a.AckStatus, &a.AcknowledgedAt, &a.ResolutionNotes,
		&a.SourceReadingID, &a.SourcePredictionID, &a.DeviceID, &a.SourceValueMgDl, &a.CreatedAt}
}

func scanAlert(row pgx.Row) (domain.Alert, error) {
	var a domain.Alert
	err := row.Scan(alertFields(&a)...)
	if errors.Is(err, pgx.ErrNoRows) {
		return a, domain.ErrNotFound
	}
	return a, err
}

// withRecipients loads the recipients of the alerts and who acknowledged each first.
func withRecipients(ctx context.Context, q querier, alerts []domain.Alert) error {
	if len(alerts) == 0 {
		return nil
	}
	ids := make([]uuid.UUID, len(alerts))
	index := map[uuid.UUID]int{}
	for i, a := range alerts {
		ids[i], index[a.ID] = a.ID, i
		alerts[i].Recipients = []domain.AlertRecipient{}
	}
	rows, err := q.Query(ctx, `
		SELECT r.id, r.alert_id, r.user_id, u.full_name, r.channel, r.delivery_status,
		       r.sent_at, r.delivered_at, r.read_at, r.acknowledged_at
		  FROM alert_recipients r JOIN users u ON u.id = r.user_id
		 WHERE r.alert_id = ANY($1)
		 ORDER BY r.created_at, r.user_id, r.channel`, ids)
	if err != nil {
		return err
	}
	recipients, err := pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.AlertRecipient, error) {
		var r domain.AlertRecipient
		err := row.Scan(&r.ID, &r.AlertID, &r.UserID, &r.FullName, &r.Channel, &r.DeliveryStatus,
			&r.SentAt, &r.DeliveredAt, &r.ReadAt, &r.AcknowledgedAt)
		return r, err
	})
	if err != nil {
		return err
	}
	first := map[uuid.UUID]domain.AlertRecipient{}
	for _, r := range recipients {
		i := index[r.AlertID]
		alerts[i].Recipients = append(alerts[i].Recipients, r)
		if r.AcknowledgedAt != nil {
			if f, ok := first[r.AlertID]; !ok || r.AcknowledgedAt.Before(*f.AcknowledgedAt) {
				first[r.AlertID] = r
			}
		}
	}
	for id, r := range first {
		alerts[index[id]].AcknowledgedBy = &domain.Actor{UserID: r.UserID, FullName: r.FullName}
	}
	return nil
}

func alertByID(ctx context.Context, q querier, id uuid.UUID) (domain.Alert, error) {
	a, err := scanAlert(q.QueryRow(ctx, alertSelect+` WHERE a.id = $1`, id))
	if err != nil {
		return a, err
	}
	list := []domain.Alert{a}
	err = withRecipients(ctx, q, list)
	return list[0], err
}

// GetAlert reads an alert with its recipients.
func (s *Store) GetAlert(ctx context.Context, id uuid.UUID) (domain.Alert, error) {
	return alertByID(ctx, s.pool, id)
}

// RaiseAlert creates an alert and its recipient rows, in one transaction
// (UC114, UC116, UC092), and created is true. It is not repeated:
//   - a sensor alert while the same sensor has a pending one of the same type;
//   - a glucose alert while the patient has one of the same type from the
//     last 30 minutes (by reading time or by when it was raised) that is
//     pending, acknowledged or resolved. A pending one is then about the new
//     reading: its value, its time and the texts still to send;
//     a dismissed one (a false alarm) or one whose reading was deleted does
//     not count;
//   - a forecast alert (predicted_low) while one from the last 30 minutes is
//     pending, acknowledged, resolved or dismissed (a false alarm still waits
//     30 minutes before the next forecast warns again), or while a critical_low
//     of the last 30 minutes is pending (SRS UC115 A1: the patient is already
//     being warned about the real low). Then the critical alert is returned.
//
// Glucose alerts go to the patient and to the caregivers with an active
// link; sensor alerts only to the patient.
func (s *Store) RaiseAlert(ctx context.Context, n domain.NewAlert, now time.Time) (domain.Alert, bool, error) {
	var id uuid.UUID
	created := false
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var err error
		id, created, err = raiseAlert(ctx, tx, n, now)
		return err
	})
	if err != nil {
		return domain.Alert{}, false, err
	}
	a, err := alertByID(ctx, s.pool, id)
	return a, created, err
}

// raiseAlert is RaiseAlert inside a transaction.
func raiseAlert(ctx context.Context, tx pgx.Tx, n domain.NewAlert, now time.Time) (id uuid.UUID, created bool, err error) {
	if err = lockPatient(ctx, tx, n.PatientID); err != nil {
		return id, false, err
	}
	var status string
	if n.DeviceID != nil {
		err = tx.QueryRow(ctx, `
			SELECT id, ack_status FROM alerts WHERE device_id = $1 AND alert_type = $2 AND ack_status = 'pending'
			 ORDER BY triggered_at DESC LIMIT 1`, *n.DeviceID, n.Type).Scan(&id, &status)
	} else if n.SourcePredictionID != nil {
		err = tx.QueryRow(ctx, `
			SELECT a.id, a.ack_status FROM alerts a
			 WHERE a.patient_id = $1 AND a.alert_type = 'critical_low' AND a.ack_status = 'pending'
			   AND (a.triggered_at >= $2 OR a.created_at >= $3)
			 ORDER BY a.triggered_at DESC LIMIT 1`,
			n.PatientID, n.TriggeredAt.Add(-domain.AlertRepeatWindow), now.Add(-domain.AlertRepeatWindow)).Scan(&id, &status)
		if err == nil {
			return id, false, nil // the critical alert keeps its own message
		}
		if !errors.Is(err, pgx.ErrNoRows) {
			return id, false, err
		}
		err = tx.QueryRow(ctx, `
			SELECT a.id, a.ack_status FROM alerts a
			 WHERE a.patient_id = $1 AND a.source_prediction_id IS NOT NULL AND a.alert_type = $2
			   AND (a.triggered_at >= $3 OR a.created_at >= $4)
			 ORDER BY a.triggered_at DESC LIMIT 1`,
			n.PatientID, n.Type, n.TriggeredAt.Add(-domain.AlertRepeatWindow), now.Add(-domain.AlertRepeatWindow)).Scan(&id, &status)
	} else {
		err = tx.QueryRow(ctx, `
			SELECT a.id, a.ack_status FROM alerts a JOIN glucose_readings gr ON gr.id = a.source_reading_id
			 WHERE gr.patient_id = $1 AND gr.deleted_at IS NULL AND a.alert_type = $2
			   AND a.ack_status IN ('pending', 'acknowledged', 'resolved')
			   AND (a.triggered_at >= $3 OR a.created_at >= $4)
			 ORDER BY a.triggered_at DESC LIMIT 1`,
			n.PatientID, n.Type, n.TriggeredAt.Add(-domain.AlertRepeatWindow), now.Add(-domain.AlertRepeatWindow)).Scan(&id, &status)
	}
	switch {
	case err == nil:
		if status == domain.AlertPending {
			// A forecast warning also moves to the newer forecast, whose time its text now
			// shows, and a critical alert to the newer reading.
			_, err = tx.Exec(ctx, `
				UPDATE alerts SET message = $2, source_prediction_id = COALESCE($3, source_prediction_id),
				       source_reading_id = COALESCE($4, source_reading_id),
				       triggered_at = CASE WHEN $4::bigint IS NULL THEN triggered_at ELSE $5 END
				 WHERE id = $1`, id, n.Message, n.SourcePredictionID, n.SourceReadingID, n.TriggeredAt)
		}
		return id, false, err
	case !errors.Is(err, pgx.ErrNoRows):
		return id, false, err
	}

	var escalateAt *time.Time
	if n.Escalate {
		t := now.Add(domain.EscalationDelay)
		escalateAt = &t
	}
	if err = tx.QueryRow(ctx, `
		INSERT INTO alerts (source_reading_id, source_prediction_id, device_id, alert_type, severity, title, message,
		                    iris_suggested_action, triggered_at, next_escalation_at)
		VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10) RETURNING id`,
		n.SourceReadingID, n.SourcePredictionID, n.DeviceID, n.Type, n.Severity, n.Title, n.Message,
		n.SuggestedAction, n.TriggeredAt, escalateAt).Scan(&id); err != nil {
		return id, false, err
	}
	_, err = tx.Exec(ctx, `
		WITH people AS (
		    SELECT p.user_id FROM patients p WHERE p.id = $2
		    UNION
		    SELECT cl.caregiver_user_id FROM caregiver_links cl
		      JOIN users u ON u.id = cl.caregiver_user_id AND u.deleted_at IS NULL AND u.account_status = 'active'
		     WHERE cl.patient_id = $2 AND cl.status = 'active' AND $3::boolean)
		INSERT INTO alert_recipients (alert_id, user_id, channel, delivery_status, sent_at, next_attempt_at)
		SELECT $1, people.user_id, c.channel, c.status, c.sent_at, c.next_at
		  FROM people
		 CROSS JOIN (VALUES ('push', 'pending', NULL::timestamptz, NULL::timestamptz),
		                    ('in_app', 'sent', now(), NULL::timestamptz)) AS c (channel, status, sent_at, next_at)`,
		id, n.PatientID, n.DeviceID == nil)
	return id, err == nil, err
}

// alertPage narrows a WHERE on alerts to one page, newest first: the filters
// are $2 to $6, the last alert of the page before is $7 and $8 (alertCursor),
// and $9 is the limit plus one, to know whether another page follows.
const alertPage = `
		   AND ($2::text IS NULL OR a.ack_status = $2)
		   AND ($3::text IS NULL OR a.alert_type = $3)
		   AND ($4::text IS NULL OR a.severity = $4)
		   AND ($5::timestamptz IS NULL OR a.triggered_at >= $5)
		   AND ($6::timestamptz IS NULL OR a.triggered_at < $6)
		   AND ($7::timestamptz IS NULL OR (a.triggered_at, a.id) < ($7, $8))
		 ORDER BY a.triggered_at DESC, a.id DESC LIMIT $9`

// alertCursor reads the cursor of a page of alerts or reports; both are nil on the first.
func alertCursor(cursor string) (*time.Time, *uuid.UUID, error) {
	if cursor == "" {
		return nil, nil, nil
	}
	t, raw, err := decodeCursor(cursor)
	if err != nil {
		return nil, nil, err
	}
	id, err := uuid.Parse(raw)
	if err != nil {
		return nil, nil, domain.Invalid("cursor", "is not a cursor returned by the API")
	}
	return &t, &id, nil
}

// CheckCursor is the 400 of a cursor that no list of alerts or reports
// returned, for callers that must know before they record the read.
func (s *Store) CheckCursor(cursor string) error {
	_, _, err := alertCursor(cursor)
	return err
}

// ListAlerts returns one page of the patient's alerts, newest first (UC120),
// through alerts.patient_id (000005) and its index.
func (s *Store) ListAlerts(ctx context.Context, patientID uuid.UUID, f domain.AlertFilter) ([]domain.Alert, string, error) {
	afterAt, afterID, err := alertCursor(f.Cursor)
	if err != nil {
		return nil, "", err
	}
	rows, err := s.pool.Query(ctx, alertSelect+` WHERE a.patient_id = $1`+alertPage,
		patientID, f.AckStatus, f.Type, f.Severity, f.From, f.To, afterAt, afterID, f.Limit+1)
	if err != nil {
		return nil, "", err
	}
	items, err := pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.Alert, error) { return scanAlert(row) })
	if err != nil {
		return nil, "", err
	}
	next := ""
	if len(items) > f.Limit {
		items = items[:f.Limit]
		last := items[len(items)-1]
		next = encodeCursor(last.TriggeredAt, last.ID.String())
	}
	return items, next, withRecipients(ctx, s.pool, items)
}

// lockedAlert is an alert locked by someone who may act on it.
type lockedAlert struct {
	patientID uuid.UUID
	status    string
	access    string // what the person may see of it
}

// lockAlertForRecipient locks the alert and returns its state and what the
// user may see of it. Only recipients who still have access act on it: the
// patient, and the caregivers whose link is still active. A caregiver whose
// link was revoked gets ErrNotFound, like anyone else.
func lockAlertForRecipient(ctx context.Context, tx pgx.Tx, alertID, userID uuid.UUID) (lockedAlert, error) {
	var l lockedAlert
	var patientID *uuid.UUID
	err := tx.QueryRow(ctx, `SELECT a.ack_status, `+alertPatient+` FROM alerts a`+alertSources+`
		 WHERE a.id = $1 FOR UPDATE OF a`, alertID).Scan(&l.status, &patientID)
	if errors.Is(err, pgx.ErrNoRows) || (err == nil && patientID == nil) {
		return lockedAlert{}, domain.ErrNotFound
	}
	if err != nil {
		return lockedAlert{}, err
	}
	var level *string
	err = tx.QueryRow(ctx, `
		SELECT `+accessOf("$3")+`
		  FROM patients p
		 WHERE p.id = $2 AND EXISTS (SELECT 1 FROM alert_recipients r WHERE r.alert_id = $1 AND r.user_id = $3)`,
		alertID, *patientID, userID).Scan(&level)
	if errors.Is(err, pgx.ErrNoRows) || (err == nil && level == nil) {
		return lockedAlert{}, domain.ErrNotFound
	}
	if err != nil {
		return lockedAlert{}, err
	}
	l.patientID, l.access = *patientID, *level
	return l, nil
}

// record writes what a caregiver did to the alert in the audit log: the
// operation when it happened now, or a read when nothing was left to do and
// the answer only shows the alert. What patients do to their own alerts is
// not recorded.
func (l lockedAlert) record(ctx context.Context, tx pgx.Tx, userID uuid.UUID, operation string, done bool, meta domain.RequestMeta) error {
	if l.access == domain.AccessPatient {
		return nil
	}
	if !done {
		operation = domain.AuditRealtimeGlucoseView
	}
	return insertAudit(ctx, tx, audit{actor: &userID, patient: &l.patientID, operation: operation, meta: meta})
}

// markHandled records on the user's delivered rows that they acknowledged the
// alert, and says whether they had not done it before.
func markHandled(ctx context.Context, tx pgx.Tx, alertID, userID uuid.UUID) (bool, error) {
	tag, err := tx.Exec(ctx, `
		UPDATE alert_recipients
		   SET delivery_status = 'acknowledged', acknowledged_at = now(),
		       read_at = COALESCE(read_at, now()), delivered_at = COALESCE(delivered_at, now())
		 WHERE alert_id = $1 AND user_id = $2 AND sent_at IS NOT NULL AND delivery_status <> 'acknowledged'`,
		alertID, userID)
	return tag.RowsAffected() > 0, err
}

// AcknowledgeAlert records the user's acknowledgement (UC118). The first one
// moves a pending alert to acknowledged and stops the escalation; Changed
// says whether that happened now. A caregiver's acknowledgement goes to the
// audit log.
func (s *Store) AcknowledgeAlert(ctx context.Context, alertID, userID uuid.UUID, meta domain.RequestMeta) (domain.AlertChange, error) {
	var c domain.AlertChange
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		alert, err := lockAlertForRecipient(ctx, tx, alertID, userID)
		if err != nil {
			return err
		}
		c.Access = alert.access
		handled, err := markHandled(ctx, tx, alertID, userID)
		if err != nil {
			return err
		}
		// A caregiver whose push never left has no row to mark, and may still be
		// the first one to acknowledge the alert.
		done := handled || alert.status == domain.AlertPending
		if err := alert.record(ctx, tx, userID, domain.AuditAlertAcknowledged, done, meta); err != nil {
			return err
		}
		if alert.status != domain.AlertPending {
			return nil
		}
		c.Changed = true
		_, err = tx.Exec(ctx, `
			UPDATE alerts SET ack_status = 'acknowledged', acknowledged_at = GREATEST(now(), triggered_at),
			       next_escalation_at = NULL
			 WHERE id = $1`, alertID)
		return err
	})
	if err != nil {
		return domain.AlertChange{}, err
	}
	c.Alert, err = alertByID(ctx, s.pool, alertID)
	return c, err
}

// ResolveAlert closes the alert as resolved or dismissed (UC119). A closed
// alert is returned unchanged. A caregiver who closes one goes to the audit log.
func (s *Store) ResolveAlert(ctx context.Context, alertID, userID uuid.UUID, status string, notes *string, meta domain.RequestMeta) (domain.AlertChange, error) {
	var c domain.AlertChange
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		alert, err := lockAlertForRecipient(ctx, tx, alertID, userID)
		if err != nil {
			return err
		}
		c.Access = alert.access
		c.Changed = alert.status != domain.AlertResolved && alert.status != domain.AlertDismissed
		if err := alert.record(ctx, tx, userID, domain.AuditAlertClosed, c.Changed, meta); err != nil || !c.Changed {
			return err
		}
		if _, err := markHandled(ctx, tx, alertID, userID); err != nil {
			return err
		}
		_, err = tx.Exec(ctx, `
			UPDATE alerts SET ack_status = $2, resolution_notes = $3, next_escalation_at = NULL,
			       acknowledged_at = COALESCE(acknowledged_at, GREATEST(now(), triggered_at))
			 WHERE id = $1`, alertID, status, notes)
		return err
	})
	if err != nil {
		return domain.AlertChange{}, err
	}
	c.Alert, err = alertByID(ctx, s.pool, alertID)
	return c, err
}

// forecastTime is the time a forecast alert (alias a) warns about: the reading its
// forecast starts from plus the horizon. NULL for the other alerts.
const forecastTime = `(SELECT COALESCE(gp.based_on_measured_at, gp.created_at) + make_interval(mins => gp.horizon_minutes)
	 FROM glucose_predictions gp WHERE gp.id = a.source_prediction_id)`

// CloseForecastAlerts resolves the forecast warnings (predicted_low) still pending
// once the time they warned about has passed: nobody needs to act on them any more,
// and they must not count as pending for the patient, the caregivers or the
// clinicians. It returns their ids, to hide them on the phones.
func (s *Store) CloseForecastAlerts(ctx context.Context, now time.Time) ([]uuid.UUID, error) {
	rows, err := s.pool.Query(ctx, `
		UPDATE alerts a SET ack_status = 'resolved', next_escalation_at = NULL,
		       acknowledged_at = GREATEST($1, a.triggered_at),
		       resolution_notes = 'Closed automatically: the forecast time passed.'
		 WHERE a.alert_type = 'predicted_low' AND a.ack_status = 'pending' AND `+forecastTime+` <= $1
		RETURNING a.id`, now)
	if err != nil {
		return nil, err
	}
	return pgx.CollectRows(rows, pgx.RowTo[uuid.UUID])
}

// MarkNotification moves one of the user's notifications to delivered or
// read (UC121). It never goes back; a notification of someone else is ErrNotFound.
func (s *Store) MarkNotification(ctx context.Context, recipientID, userID uuid.UUID, status string) error {
	sql := `UPDATE alert_recipients SET delivery_status = 'delivered', delivered_at = now()
		 WHERE id = $1 AND user_id = $2 AND delivery_status = 'sent'`
	if status == domain.DeliveryRead {
		sql = `UPDATE alert_recipients SET delivery_status = 'read', read_at = now(), delivered_at = COALESCE(delivered_at, now())
			 WHERE id = $1 AND user_id = $2 AND delivery_status IN ('sent', 'delivered')`
	}
	tag, err := s.pool.Exec(ctx, sql, recipientID, userID)
	if err != nil || tag.RowsAffected() > 0 {
		return err
	}
	var exists bool
	if err := s.pool.QueryRow(ctx, `SELECT EXISTS (SELECT 1 FROM alert_recipients WHERE id = $1 AND user_id = $2)`,
		recipientID, userID).Scan(&exists); err != nil {
		return err
	}
	if !exists {
		return domain.ErrNotFound
	}
	return nil
}

// AlertUsers lists the people who received the alert and may still see it
// (the patient and the caregivers with an active link), except one.
func (s *Store) AlertUsers(ctx context.Context, alertID uuid.UUID, except uuid.UUID) ([]uuid.UUID, error) {
	rows, err := s.pool.Query(ctx, `
		SELECT DISTINCT r.user_id
		  FROM alerts a`+alertSources+`
		  JOIN patients p ON p.id = `+alertPatient+`
		  JOIN alert_recipients r ON r.alert_id = a.id
		 WHERE a.id = $1 AND r.user_id <> $2 AND (`+accessOf("r.user_id")+`) IS NOT NULL`, alertID, except)
	if err != nil {
		return nil, err
	}
	return pgx.CollectRows(rows, pgx.RowTo[uuid.UUID])
}

// --- Push outbox (UC116) -----------------------------------------------------

// ClaimPushJobs takes up to limit pending push notifications that are due.
// Each one is leased for 2 minutes and its attempts counted: if the API stops
// while sending, another instance picks it up afterwards. A notification
// already tried MaxPushAttempts times is given up instead, and its alert
// escalated at once (UC116 A1).
func (s *Store) ClaimPushJobs(ctx context.Context, now time.Time, limit int) ([]domain.PushJob, error) {
	if _, err := s.pool.Exec(ctx, `
		WITH gave_up AS (
		    UPDATE alert_recipients SET delivery_status = 'failed', next_attempt_at = NULL,
		           last_error = left('Gave up after ' || attempts || ' attempts. ' || COALESCE(last_error, ''), 255)
		     WHERE channel = 'push' AND delivery_status = 'pending' AND attempts >= $2 AND next_attempt_at <= $1
		    RETURNING alert_id)
		UPDATE alerts SET next_escalation_at = $1
		 WHERE id IN (SELECT alert_id FROM gave_up) AND next_escalation_at > $1`, now, domain.MaxPushAttempts); err != nil {
		return nil, err
	}
	rows, err := s.pool.Query(ctx, `
		UPDATE alert_recipients r SET next_attempt_at = $1::timestamptz + interval '2 minutes', attempts = r.attempts + 1
		 WHERE r.id IN (SELECT id FROM alert_recipients
		                 WHERE channel = 'push' AND delivery_status = 'pending' AND attempts < $3
		                   AND (next_attempt_at IS NULL OR next_attempt_at <= $1)
		                 ORDER BY created_at LIMIT $2 FOR UPDATE SKIP LOCKED)
		RETURNING r.id, r.alert_id, r.user_id, r.attempts`, now, limit, domain.MaxPushAttempts)
	if err != nil {
		return nil, err
	}
	jobs, err := pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.PushJob, error) {
		var j domain.PushJob
		err := row.Scan(&j.RecipientID, &j.AlertID, &j.UserID, &j.Attempts)
		return j, err
	})
	if err != nil || len(jobs) == 0 {
		return jobs, err
	}
	ids, alertIDs, userIDs := make([]uuid.UUID, len(jobs)), make([]uuid.UUID, len(jobs)), make([]uuid.UUID, len(jobs))
	for i, j := range jobs {
		ids[i], alertIDs[i], userIDs[i] = j.RecipientID, j.AlertID, j.UserID
	}
	type info struct {
		typ, severity, title, message, status string
		patient, patientUser                  uuid.UUID
		patientName                           string
		access                                *string
		forecastAt                            *time.Time
	}
	infos := map[uuid.UUID]info{}
	rows, err = s.pool.Query(ctx, `
		SELECT j.id, a.alert_type, a.severity, a.title, a.message, a.ack_status, p.id, p.user_id, u.full_name,
		       `+accessOf("j.user_id")+`, `+forecastTime+`
		  FROM unnest($1::uuid[], $2::uuid[], $3::uuid[]) AS j (id, alert_id, user_id)
		  JOIN alerts a ON a.id = j.alert_id`+alertSources+`
		  JOIN patients p ON p.id = `+alertPatient+`
		  JOIN users u ON u.id = p.user_id`, ids, alertIDs, userIDs)
	if err != nil {
		return nil, err
	}
	for rows.Next() {
		var id uuid.UUID
		var i info
		if err := rows.Scan(&id, &i.typ, &i.severity, &i.title, &i.message, &i.status, &i.patient, &i.patientUser, &i.patientName, &i.access, &i.forecastAt); err != nil {
			rows.Close()
			return nil, err
		}
		infos[id] = i
	}
	if err := rows.Err(); err != nil {
		return nil, err
	}
	tokens, err := s.ActiveTokens(ctx, userIDs)
	if err != nil {
		return nil, err
	}
	for k, j := range jobs {
		i := infos[j.RecipientID]
		jobs[k].AlertType, jobs[k].Severity, jobs[k].Title, jobs[k].Message, jobs[k].AckStatus = i.typ, i.severity, i.title, i.message, i.status
		jobs[k].PatientID, jobs[k].PatientUserID, jobs[k].PatientName = i.patient, i.patientUser, i.patientName
		jobs[k].ForecastAt = i.forecastAt
		if i.access != nil {
			jobs[k].Access = *i.access
		}
		jobs[k].Tokens = tokens[j.UserID]
	}
	return jobs, nil
}

// The results of a push are written only while the row is still the one the
// worker claimed (same attempt): a worker whose lease expired, and whose row
// another instance claimed again, changes nothing.

// PushSent records that FCM accepted the notification.
func (s *Store) PushSent(ctx context.Context, recipientID uuid.UUID, attempt int, providerID string) error {
	_, err := s.pool.Exec(ctx, `
		UPDATE alert_recipients SET delivery_status = 'sent', sent_at = now(), provider_message_id = NULLIF($3, ''),
		       last_error = NULL, next_attempt_at = NULL
		 WHERE id = $1 AND delivery_status = 'pending' AND attempts = $2`, recipientID, attempt, providerID)
	return err
}

// PushRetry leaves the notification pending until retryAt.
func (s *Store) PushRetry(ctx context.Context, recipientID uuid.UUID, attempt int, retryAt time.Time, reason string) error {
	_, err := s.pool.Exec(ctx, `
		UPDATE alert_recipients SET next_attempt_at = $3, last_error = left($4, 255)
		 WHERE id = $1 AND delivery_status = 'pending' AND attempts = $2`, recipientID, attempt, retryAt, reason)
	return err
}

// PushFailed gives up on the notification. With escalate, a critical alert
// that could not reach someone is escalated at once (UC116 A1).
func (s *Store) PushFailed(ctx context.Context, recipientID uuid.UUID, attempt int, reason string, escalate bool) error {
	return database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var alertID uuid.UUID
		err := tx.QueryRow(ctx, `
			UPDATE alert_recipients SET delivery_status = 'failed', last_error = left($3, 255), next_attempt_at = NULL
			 WHERE id = $1 AND delivery_status = 'pending' AND attempts = $2 RETURNING alert_id`,
			recipientID, attempt, reason).Scan(&alertID)
		if errors.Is(err, pgx.ErrNoRows) || (err == nil && !escalate) {
			return nil
		}
		if err != nil {
			return err
		}
		_, err = tx.Exec(ctx, `
			UPDATE alerts SET next_escalation_at = now()
			 WHERE id = $1 AND next_escalation_at > now()`, alertID)
		return err
	})
}

// ReleasePushJobs gives back claimed notifications that were not tried (the
// API is stopping), so that another instance sends them at once.
func (s *Store) ReleasePushJobs(ctx context.Context, jobs []domain.PushJob) error {
	ids, attempts := make([]uuid.UUID, len(jobs)), make([]int, len(jobs))
	for i, j := range jobs {
		ids[i], attempts[i] = j.RecipientID, j.Attempts
	}
	_, err := s.pool.Exec(ctx, `
		UPDATE alert_recipients r SET attempts = r.attempts - 1, next_attempt_at = NULL
		  FROM unnest($1::uuid[], $2::int[]) AS j (id, attempts)
		 WHERE r.id = j.id AND r.delivery_status = 'pending' AND r.attempts = j.attempts`, ids, attempts)
	return err
}

// --- Push tokens (UC008, UC009) ---------------------------------------------

// RegisterPushToken stores the token for the user. A known token is returned
// (created is false) and moves to the user if another user of the phone had it.
func (s *Store) RegisterPushToken(ctx context.Context, userID uuid.UUID, platform, token string) (domain.PushToken, bool, error) {
	var t domain.PushToken
	var inserted bool
	err := s.pool.QueryRow(ctx, `
		INSERT INTO notification_tokens (user_id, platform, push_token) VALUES ($1, $2, $3)
		ON CONFLICT (push_token) DO UPDATE SET user_id = EXCLUDED.user_id, platform = EXCLUDED.platform, is_active = TRUE
		RETURNING id, user_id, platform, push_token, is_active, created_at, updated_at, (xmax = 0)`,
		userID, platform, token).Scan(&t.ID, &t.UserID, &t.Platform, &t.Token, &t.IsActive, &t.CreatedAt, &t.UpdatedAt, &inserted)
	return t, inserted, err
}

// UnregisterPushToken deletes one of the user's tokens (sign-out).
func (s *Store) UnregisterPushToken(ctx context.Context, userID, tokenID uuid.UUID) error {
	tag, err := s.pool.Exec(ctx, `DELETE FROM notification_tokens WHERE id = $1 AND user_id = $2`, tokenID, userID)
	if err == nil && tag.RowsAffected() == 0 {
		return domain.ErrNotFound
	}
	return err
}

// ActiveTokens returns the active push tokens of each user.
func (s *Store) ActiveTokens(ctx context.Context, userIDs []uuid.UUID) (map[uuid.UUID][]domain.PushToken, error) {
	rows, err := s.pool.Query(ctx, `
		SELECT id, user_id, platform, push_token, is_active, created_at, updated_at
		  FROM notification_tokens WHERE user_id = ANY($1) AND is_active ORDER BY updated_at DESC`, userIDs)
	if err != nil {
		return nil, err
	}
	list, err := pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.PushToken, error) {
		var t domain.PushToken
		err := row.Scan(&t.ID, &t.UserID, &t.Platform, &t.Token, &t.IsActive, &t.CreatedAt, &t.UpdatedAt)
		return t, err
	})
	out := map[uuid.UUID][]domain.PushToken{}
	for _, t := range list {
		out[t.UserID] = append(out[t.UserID], t)
	}
	return out, err
}

// DeactivatePushToken stops using a token that FCM no longer accepts (UC009).
func (s *Store) DeactivatePushToken(ctx context.Context, tokenID uuid.UUID) error {
	_, err := s.pool.Exec(ctx, `UPDATE notification_tokens SET is_active = FALSE WHERE id = $1`, tokenID)
	return err
}

// --- Escalation (UC117) ------------------------------------------------------

// EscalateNext runs the next escalation step of one critical alert that is
// due: SMS to the caregivers first, then to the emergency contacts by
// priority, one every 3 minutes. found is false when nothing is due. An
// alert whose reading, patient or patient account was deleted, or that is
// no longer pending, stops escalating.
func (s *Store) EscalateNext(ctx context.Context, now time.Time) (found bool, err error) {
	err = database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var alertID, patientID uuid.UUID
		var patientName, alertType string
		var value *int
		var measuredAt time.Time
		var step int
		var stop bool
		err := tx.QueryRow(ctx, `
			SELECT a.id, p.id, u.full_name, a.alert_type, gr.value_mg_dl, gr.measured_at, a.escalation_step,
			       (a.ack_status <> 'pending' OR gr.deleted_at IS NOT NULL OR p.deleted_at IS NOT NULL OR u.deleted_at IS NOT NULL)
			  FROM alerts a
			  JOIN glucose_readings gr ON gr.id = a.source_reading_id
			  JOIN patients p ON p.id = gr.patient_id
			  JOIN users u ON u.id = p.user_id
			 WHERE a.next_escalation_at <= $1
			 ORDER BY a.next_escalation_at LIMIT 1
			   FOR UPDATE OF a SKIP LOCKED`, now).Scan(&alertID, &patientID, &patientName, &alertType, &value, &measuredAt, &step, &stop)
		if errors.Is(err, pgx.ErrNoRows) {
			return nil
		}
		if err != nil {
			return err
		}
		found = true
		if stop || step >= domain.MaxEscalationSteps {
			_, err = tx.Exec(ctx, `UPDATE alerts SET next_escalation_at = NULL WHERE id = $1`, alertID)
			return err
		}
		step++
		next := now.Add(domain.EscalationInterval)
		nextAt := &next
		if step == 1 {
			// Caregivers with alerts_only permission get the text without the value.
			withValue := domain.EscalationText(patientName, alertType, value, measuredAt, true)
			withoutValue := domain.EscalationText(patientName, alertType, nil, measuredAt, true)
			if _, err := tx.Exec(ctx, `
				WITH carers AS (
				    SELECT cl.caregiver_user_id AS user_id, u.phone, cl.permission_level
				      FROM caregiver_links cl
				      JOIN users u ON u.id = cl.caregiver_user_id
				     WHERE cl.patient_id = $2 AND cl.status = 'active' AND u.phone IS NOT NULL
				       AND u.deleted_at IS NULL AND u.account_status = 'active'),
				rows AS (
				    INSERT INTO alert_recipients (alert_id, user_id, channel)
				    SELECT $1, user_id, 'sms' FROM carers
				    ON CONFLICT (alert_id, user_id, channel) DO NOTHING
				    RETURNING id, user_id)
				INSERT INTO sms_messages (alert_id, alert_recipient_id, escalation_step, phone, body, next_attempt_at)
				SELECT $1, rows.id, 1, carers.phone,
				       CASE WHEN carers.permission_level = 'alerts_only' THEN $4 ELSE $3 END, $5
				  FROM rows JOIN carers ON carers.user_id = rows.user_id`,
				alertID, patientID, withValue, withoutValue, now); err != nil {
				return err
			}
		} else {
			// The next contact by priority whose number was not texted for this alert.
			// Not the contact at a position: the patient may add, remove or reorder
			// them while the alert escalates, and nobody may be skipped.
			var contactID uuid.UUID
			var phone string
			err := tx.QueryRow(ctx, `
				SELECT e.id, e.phone FROM emergency_contacts e
				 WHERE e.patient_id = $1 AND e.notify_by_sms
				   AND NOT EXISTS (SELECT 1 FROM sms_messages m
				                    WHERE m.alert_id = $2 AND m.alert_recipient_id IS NULL AND m.phone = e.phone)
				 ORDER BY e.call_priority, e.created_at, e.id LIMIT 1`, patientID, alertID).Scan(&contactID, &phone)
			switch {
			case errors.Is(err, pgx.ErrNoRows):
				nextAt = nil // every contact was texted: the alert stays pending for the patient
			case err != nil:
				return err
			default:
				body := domain.EscalationText(patientName, alertType, value, measuredAt, false)
				if _, err := tx.Exec(ctx, `
					INSERT INTO sms_messages (alert_id, emergency_contact_id, escalation_step, phone, body, next_attempt_at)
					VALUES ($1, $2, $3, $4, $5, $6)`, alertID, contactID, step, phone, body, now); err != nil {
					return err
				}
			}
		}
		_, err = tx.Exec(ctx, `UPDATE alerts SET escalation_step = $2, next_escalation_at = $3 WHERE id = $1`,
			alertID, step, nextAt)
		return err
	})
	return found, err
}

// ClaimSMSJobs takes up to limit pending SMS that are due, leased for 2
// minutes, after giving up the texts already tried MaxSMSAttempts times. The
// escalations come first: a notice to a new contact must never delay the
// text of a critical alert.
// Each job says when it must not be sent any more: the patient's account was
// deleted, its alert was closed, the caregiver's link was revoked, or (for the
// notice to a new emergency contact, which has no alert) the contact was
// removed, turned the texts off or changed number meanwhile.
// A caregiver who has alerts_only by now gets the text without the glucose
// value, even if it was queued with it.
func (s *Store) ClaimSMSJobs(ctx context.Context, now time.Time, limit int) ([]domain.SMSJob, error) {
	if _, err := s.pool.Exec(ctx, `
		WITH gave_up AS (
		    UPDATE sms_messages SET status = 'failed',
		           last_error = left('Gave up after ' || attempts || ' attempts. ' || COALESCE(last_error, ''), 255)
		     WHERE status = 'pending' AND attempts >= $2 AND next_attempt_at <= $1
		    RETURNING alert_recipient_id)
		UPDATE alert_recipients SET delivery_status = 'failed'
		 WHERE id IN (SELECT alert_recipient_id FROM gave_up) AND delivery_status = 'pending'`, now, domain.MaxSMSAttempts); err != nil {
		return nil, err
	}
	rows, err := s.pool.Query(ctx, `
		WITH claimed AS (
		    UPDATE sms_messages m SET next_attempt_at = $1::timestamptz + interval '2 minutes', attempts = m.attempts + 1
		     WHERE m.id IN (SELECT id FROM sms_messages WHERE status = 'pending' AND next_attempt_at <= $1 AND attempts < $3
		                     ORDER BY purpose = 'escalation' DESC, created_at LIMIT $2 FOR UPDATE SKIP LOCKED)
		    RETURNING m.id, m.purpose, m.patient_id, m.alert_id, m.alert_recipient_id, m.emergency_contact_id,
		              m.phone, m.body, m.attempts, m.created_at)
		SELECT c.id, c.phone, c.body, c.attempts, c.purpose = 'contact_notice',
		       CASE WHEN p.deleted_at IS NOT NULL THEN 'The patient''s account was deleted before the text was sent.'
		            WHEN c.purpose = 'contact_notice' AND (ec.id IS NULL OR NOT ec.notify_by_sms OR ec.phone <> c.phone)
		                 THEN 'The contact was removed or changed before the text was sent.'
		            WHEN a.ack_status <> 'pending' THEN 'The alert was closed before the text was sent.'
		            WHEN r.id IS NOT NULL AND (`+accessOf("r.user_id")+`) IS NULL
		                 THEN 'The caregiver no longer follows the patient.'
		            ELSE '' END,
		       COALESCE(r.id IS NOT NULL AND (`+accessOf("r.user_id")+`) = 'alerts_only', FALSE),
		       COALESCE(pu.full_name, ''), COALESCE(a.alert_type, ''), COALESCE(gr.measured_at, c.created_at)
		  FROM claimed c
		  LEFT JOIN alerts a ON a.id = c.alert_id`+alertSources+`
		  LEFT JOIN patients p ON p.id = COALESCE(c.patient_id, `+alertPatient+`)
		  LEFT JOIN users pu ON pu.id = p.user_id
		  LEFT JOIN alert_recipients r ON r.id = c.alert_recipient_id
		  LEFT JOIN emergency_contacts ec ON ec.id = c.emergency_contact_id
		 ORDER BY c.purpose = 'escalation' DESC, c.created_at`, now, limit, domain.MaxSMSAttempts)
	if err != nil {
		return nil, err
	}
	return pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.SMSJob, error) {
		var j domain.SMSJob
		var alertsOnly bool
		var patientName, alertType string
		var measuredAt time.Time
		err := row.Scan(&j.ID, &j.Phone, &j.Body, &j.Attempts, &j.Notice, &j.Cancelled, &alertsOnly, &patientName, &alertType, &measuredAt)
		if alertsOnly {
			// The level may have changed since the text was queued: no value.
			j.Body = domain.EscalationText(patientName, alertType, nil, measuredAt, true)
		}
		return j, err
	})
}

// Like the push results, the SMS results are fenced by the attempt the
// worker claimed.

// SMSSent records that the provider accepted the SMS.
func (s *Store) SMSSent(ctx context.Context, id uuid.UUID, attempt int, provider, providerID string) error {
	return database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var recipient *uuid.UUID
		err := tx.QueryRow(ctx, `
			UPDATE sms_messages SET status = 'sent', sent_at = now(), provider = $3,
			       provider_message_id = NULLIF($4, ''), last_error = NULL
			 WHERE id = $1 AND status = 'pending' AND attempts = $2 RETURNING alert_recipient_id`,
			id, attempt, provider, providerID).Scan(&recipient)
		if errors.Is(err, pgx.ErrNoRows) || (err == nil && recipient == nil) {
			return nil
		}
		if err != nil {
			return err
		}
		_, err = tx.Exec(ctx, `
			UPDATE alert_recipients SET delivery_status = 'sent', sent_at = now(), provider_message_id = NULLIF($2, '')
			 WHERE id = $1 AND delivery_status = 'pending'`, *recipient, providerID)
		return err
	})
}

// SMSRetry leaves the SMS pending until retryAt.
func (s *Store) SMSRetry(ctx context.Context, id uuid.UUID, attempt int, retryAt time.Time, reason string) error {
	_, err := s.pool.Exec(ctx, `
		UPDATE sms_messages SET next_attempt_at = $3, last_error = left($4, 255)
		 WHERE id = $1 AND status = 'pending' AND attempts = $2`, id, attempt, retryAt, reason)
	return err
}

// SMSFailed gives up on the SMS (UC117 A1), and on the caregiver's sms row.
func (s *Store) SMSFailed(ctx context.Context, id uuid.UUID, attempt int, reason string) error {
	return database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var recipient *uuid.UUID
		err := tx.QueryRow(ctx, `
			UPDATE sms_messages SET status = 'failed', last_error = left($3, 255)
			 WHERE id = $1 AND status = 'pending' AND attempts = $2 RETURNING alert_recipient_id`,
			id, attempt, reason).Scan(&recipient)
		if errors.Is(err, pgx.ErrNoRows) || (err == nil && recipient == nil) {
			return nil
		}
		if err != nil {
			return err
		}
		_, err = tx.Exec(ctx, `UPDATE alert_recipients SET delivery_status = 'failed' WHERE id = $1 AND delivery_status = 'pending'`, *recipient)
		return err
	})
}

// ReleaseSMSJobs gives back claimed texts that were not tried (the API is stopping).
func (s *Store) ReleaseSMSJobs(ctx context.Context, jobs []domain.SMSJob) error {
	ids, attempts := make([]uuid.UUID, len(jobs)), make([]int, len(jobs))
	for i, j := range jobs {
		ids[i], attempts[i] = j.ID, j.Attempts
	}
	_, err := s.pool.Exec(ctx, `
		UPDATE sms_messages m SET attempts = m.attempts - 1, next_attempt_at = now()
		  FROM unnest($1::uuid[], $2::int[]) AS j (id, attempts)
		 WHERE m.id = j.id AND m.status = 'pending' AND m.attempts = j.attempts`, ids, attempts)
	return err
}

// SMSStatus applies a delivery receipt from the provider (UC121).
func (s *Store) SMSStatus(ctx context.Context, providerID string, delivered bool, reason string) error {
	return database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var recipient *uuid.UUID
		var err error
		if delivered {
			err = tx.QueryRow(ctx, `
				UPDATE sms_messages SET status = 'delivered', delivered_at = GREATEST(now(), sent_at)
				 WHERE provider_message_id = $1 AND status = 'sent' RETURNING alert_recipient_id`, providerID).Scan(&recipient)
		} else {
			err = tx.QueryRow(ctx, `
				UPDATE sms_messages SET status = 'failed', last_error = left($2, 255)
				 WHERE provider_message_id = $1 AND status = 'sent' RETURNING alert_recipient_id`, providerID, reason).Scan(&recipient)
		}
		if errors.Is(err, pgx.ErrNoRows) || (err == nil && recipient == nil) {
			return nil
		}
		if err != nil {
			return err
		}
		if delivered {
			_, err = tx.Exec(ctx, `
				UPDATE alert_recipients SET delivery_status = 'delivered', delivered_at = GREATEST(now(), sent_at)
				 WHERE id = $1 AND delivery_status = 'sent'`, *recipient)
		} else {
			_, err = tx.Exec(ctx, `UPDATE alert_recipients SET delivery_status = 'failed' WHERE id = $1 AND delivery_status = 'sent'`, *recipient)
		}
		return err
	})
}

// --- Manual readings that change after their alert (UC084) -----------------

// dismissReadingAlert closes, with a note, the pending alert of a manual
// reading that was deleted or (onlyIfInside) corrected to a value inside the
// patient's critical limits. Its escalation and pending pushes stop with it.
func dismissReadingAlert(ctx context.Context, tx pgx.Tx, readingID int64, note string, onlyIfInside bool) error {
	_, err := tx.Exec(ctx, `
		UPDATE alerts a SET ack_status = 'dismissed', resolution_notes = $2, next_escalation_at = NULL,
		       acknowledged_at = GREATEST(now(), a.triggered_at)
		  FROM glucose_readings gr JOIN patients p ON p.id = gr.patient_id
		 WHERE gr.id = a.source_reading_id AND a.source_reading_id = $1 AND a.ack_status = 'pending'
		   AND NOT ($3::boolean AND ((a.alert_type = 'critical_low' AND gr.value_mg_dl <= p.critical_low_mg_dl)
		                          OR (a.alert_type = 'critical_high' AND gr.value_mg_dl >= p.critical_high_mg_dl)))`,
		readingID, note, onlyIfInside)
	return err
}

// ReadingHasAlert says whether there is an alert, open or closed, about this reading.
func (s *Store) ReadingHasAlert(ctx context.Context, readingID int64) (has bool, err error) {
	err = s.pool.QueryRow(ctx, `SELECT EXISTS (SELECT 1 FROM alerts WHERE source_reading_id = $1)`, readingID).Scan(&has)
	return has, err
}

// --- Sensor monitoring (UC092, UC078) ---------------------------------------

// DisconnectSilentSensors marks disconnected the active CGM sensors without
// data for 20 minutes and returns them, so each gets one alert. One fed by a
// connected account is always hours behind: its job says when the provider
// refuses it, and here it is silent after a day without any answer (another
// ENCRYPTION_KEY, a registration that ended, Dexcom no longer configured).
func (s *Store) DisconnectSilentSensors(ctx context.Context, now time.Time) ([]domain.Device, error) {
	// Also the sensors already disconnected, silent for less than a day, whose warning
	// was never raised: the job marks a sensor disconnected first and raises the alert
	// after, so an alert that failed (a database error, a restart) is raised next time.
	const accountSilent = `EXISTS (
		    SELECT 1 FROM external_data_connections c
		     WHERE c.device_id = d.id AND c.deleted_at IS NULL AND c.refresh_token IS NOT NULL
		       AND COALESCE(c.last_synced_at, c.created_at) < $2`
	rows, err := s.pool.Query(ctx, `
		WITH silent AS (
		    UPDATE devices d SET connection_status = 'disconnected'
		      FROM device_types t
		     WHERE t.id = d.device_type_id AND t.code = 'cgm_sensor' AND d.deleted_at IS NULL
		       AND d.connection_status = 'active'
		       AND ((d.last_synced_at < $1 AND NOT `+accountFed+`) OR `+accountSilent+`))
		    RETURNING d.id),
		unwarned AS (
		    SELECT d.id FROM devices d JOIN device_types t ON t.id = d.device_type_id
		     WHERE t.code = 'cgm_sensor' AND d.deleted_at IS NULL AND d.connection_status = 'disconnected'
		       AND ((d.last_synced_at < $1 AND d.last_synced_at > $2 AND NOT `+accountFed+`
		             AND NOT EXISTS (SELECT 1 FROM alerts a WHERE a.device_id = d.id
		                                AND a.alert_type = 'sensor_disconnected' AND a.triggered_at >= d.last_synced_at))
		            OR `+accountSilent+`
		                AND NOT EXISTS (SELECT 1 FROM alerts a WHERE a.device_id = d.id AND a.alert_type = 'sensor_disconnected'
		                                   AND a.triggered_at >= COALESCE(c.last_synced_at, c.created_at)))))
		SELECT `+deviceColumns+deviceFrom+` JOIN (SELECT id FROM silent UNION SELECT id FROM unwarned) due ON due.id = d.id`,
		now.Add(-domain.SensorSilence), now.Add(-24*time.Hour))
	return collectDevices(rows, err)
}

// ExpiringSensors are the CGM sensors in use that expire within 24 hours and
// were not warned about yet.
func (s *Store) ExpiringSensors(ctx context.Context, now time.Time) ([]domain.Device, error) {
	return collectDevices(s.pool.Query(ctx, `SELECT `+deviceColumns+deviceFrom+`
		 WHERE dt.code = 'cgm_sensor' AND d.deleted_at IS NULL
		   AND d.connection_status IN ('active', 'warming_up', 'disconnected')
		   AND d.sensor_expires_at > $1 AND d.sensor_expires_at <= $2
		   AND NOT EXISTS (SELECT 1 FROM alerts a WHERE a.device_id = d.id AND a.alert_type = 'sensor_expiring')`,
		now, now.Add(domain.SensorExpiryNotice)))
}

// ExpireSensors marks expired the sensors whose end of life has passed (UC078 A1).
func (s *Store) ExpireSensors(ctx context.Context, now time.Time) (int64, error) {
	tag, err := s.pool.Exec(ctx, `
		UPDATE devices d SET connection_status = 'expired'
		  FROM device_types t
		 WHERE t.id = d.device_type_id AND t.code = 'cgm_sensor' AND d.deleted_at IS NULL
		   AND d.connection_status IN ('active', 'warming_up', 'disconnected') AND d.sensor_expires_at <= $1`, now)
	return tag.RowsAffected(), err
}
