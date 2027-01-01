package repository

import (
	"context"
	"errors"
	"fmt"
	"sort"
	"time"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"

	"github.com/voltik/voltik/backend/internal/database"
	"github.com/voltik/voltik/backend/internal/domain"
)

// What caregivers and clinicians see of the patients they follow (DVT-87).
// Every read of a patient's data is recorded in the audit log in the same
// transaction as the check of the access.

// latestGlucose is the newest reading of patient p, for a LEFT JOIN LATERAL.
const latestGlucose = `
	SELECT gr.value_mg_dl, gr.trend, gr.measured_at FROM glucose_readings gr
	 WHERE gr.patient_id = p.id AND gr.deleted_at IS NULL
	 ORDER BY gr.measured_at DESC, gr.id DESC LIMIT 1`

// listTimeout is how long a query of a list may last, and how long a
// clinician's list may wait for its turn.
const listTimeout = 15 * time.Second

// readList runs fn, which reads a list of followed patients, in a transaction
// whose queries stop after 15 seconds. The lists read the glucose of every
// patient of the caller and share a pool of few connections with the rest of
// the API, so a slow one must not keep its connection.
func (s *Store) readList(ctx context.Context, fn func(pgx.Tx) error) error {
	return database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		if _, err := tx.Exec(ctx, fmt.Sprintf(`SET LOCAL statement_timeout = %d`, listTimeout.Milliseconds())); err != nil {
			return err
		}
		return fn(tx)
	})
}

// waitForClinicianList takes a place among the clinicians' lists that run at
// the same time, and returns how to give it back. After listTimeout without
// one, the answer is 503 (database.IsUnavailable), like that of a slow query.
func (s *Store) waitForClinicianList(ctx context.Context) (func(), error) {
	ctx, cancel := context.WithTimeout(ctx, listTimeout)
	defer cancel()
	select {
	case s.clinicianLists <- struct{}{}:
		return func() { <-s.clinicianLists }, nil
	case <-ctx.Done():
		return nil, ctx.Err()
	}
}

// nameMatches keeps the patients whose name ($n) contains the search, without
// regard to case or accents; a NULL search keeps everyone.
func nameMatches(n string) string {
	return `(` + n + `::text IS NULL OR strpos(voltik_search_key(u.full_name), voltik_search_key(` + n + `)) > 0)`
}

// listFilter applies a PatientListQuery filter ($f) to the columns pending,
// value_mg_dl, target_min and target_max.
func listFilter(f string) string {
	return `(` + f + `::text <> 'with_alerts' OR pending > 0)
	   AND (` + f + `::text <> 'out_of_range' OR value_mg_dl < target_min OR value_mg_dl > target_max)`
}

// snapshot builds the latest glucose from nullable columns.
func snapshot(value *int, trend *string, at *time.Time, t domain.Thresholds) *domain.GlucoseSnapshot {
	if value == nil || trend == nil || at == nil {
		return nil
	}
	return domain.SnapshotOf(domain.GlucoseReading{ValueMgDl: *value, Trend: *trend, MeasuredAt: *at}, t)
}

// ListFollowedPatients returns the patients the user follows as a caregiver
// (UC066): those with pending critical alerts first, then those with other
// pending alerts, then the rest by name. It records realtime_glucose_view for
// every patient whose values it returns.
func (s *Store) ListFollowedPatients(ctx context.Context, userID uuid.UUID, q domain.PatientListQuery, now time.Time, meta domain.RequestMeta) ([]domain.FollowedPatient, error) {
	var out []domain.FollowedPatient
	err := s.readList(ctx, func(tx pgx.Tx) error {
		rows, err := tx.Query(ctx, `
			SELECT link_id, patient_id, full_name, permission_level, linked_at, target_min, target_max, critical_low, critical_high,
			       value_mg_dl, trend, measured_at, connected_account, pending, pending_critical
			  FROM (SELECT cl.id AS link_id, p.id AS patient_id, u.full_name, cl.permission_level, cl.linked_at,
			               p.target_min_mg_dl AS target_min, p.target_max_mg_dl AS target_max,
			               p.critical_low_mg_dl AS critical_low, p.critical_high_mg_dl AS critical_high,
			               g.value_mg_dl, g.trend, g.measured_at, n.pending, n.pending_critical,
			               (SELECT c.provider FROM external_data_connections c
			                 WHERE c.patient_id = p.id AND c.deleted_at IS NULL) AS connected_account
			          FROM caregiver_links cl
			          JOIN patients p ON p.id = cl.patient_id AND p.deleted_at IS NULL
			          JOIN users u ON u.id = p.user_id AND u.deleted_at IS NULL
			          LEFT JOIN LATERAL (`+latestGlucose+`) g ON cl.permission_level <> 'alerts_only'
			          CROSS JOIN LATERAL (
			              SELECT count(*)::int AS pending, count(*) FILTER (WHERE a.severity = 'critical')::int AS pending_critical
			                FROM alerts a WHERE a.patient_id = p.id AND a.ack_status = 'pending') n
			         WHERE cl.caregiver_user_id = $1 AND cl.status = 'active' AND `+nameMatches("$2")+`) f
			 WHERE `+listFilter("$3")+`
			 ORDER BY pending_critical > 0 DESC, pending > 0 DESC, full_name, link_id`, userID, q.Name, q.Filter)
		if err != nil {
			return err
		}
		out, err = pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.FollowedPatient, error) {
			var p domain.FollowedPatient
			var t domain.Thresholds
			var value *int
			var trend *string
			var at *time.Time
			err := row.Scan(&p.LinkID, &p.PatientID, &p.FullName, &p.PermissionLevel, &p.LinkedAt,
				&t.TargetMin, &t.TargetMax, &t.CriticalLow, &t.CriticalHigh, &value, &trend, &at,
				&p.ConnectedAccount, &p.PendingAlerts, &p.PendingCriticalAlerts)
			p.LatestGlucose = snapshot(value, trend, at, t)
			return p, err
		})
		if err != nil {
			return err
		}

		// The small chart, and the audit, of the patients whose values are shown.
		var shown []uuid.UUID
		index := map[uuid.UUID]int{}
		for i, p := range out {
			if domain.ShowsValues(p.PermissionLevel) {
				shown = append(shown, p.PatientID)
				index[p.PatientID] = i
				out[i].RecentSeries = []domain.SeriesPoint{}
			}
		}
		if len(shown) == 0 {
			return nil
		}
		from := now.Add(-domain.RecentSeriesRange).Truncate(domain.RecentSeriesBucket)
		rows, err = tx.Query(ctx, `
			SELECT patient_id, date_bin($2::interval, measured_at, $3),
			       round(avg(value_mg_dl))::int, min(value_mg_dl), max(value_mg_dl), count(*)::int
			  FROM glucose_readings
			 WHERE patient_id = ANY($1) AND deleted_at IS NULL AND measured_at >= $3 AND measured_at < $4
			 GROUP BY 1, 2 ORDER BY 1, 2`,
			shown, fmt.Sprintf("%d seconds", int(domain.RecentSeriesBucket.Seconds())), from, now)
		if err != nil {
			return err
		}
		var patient uuid.UUID
		var point domain.SeriesPoint
		_, err = pgx.ForEachRow(rows, []any{&patient, &point.BucketStart, &point.Mean, &point.Min, &point.Max, &point.Count}, func() error {
			i := index[patient]
			out[i].RecentSeries = append(out[i].RecentSeries, point)
			return nil
		})
		if err != nil {
			return err
		}
		return insertReads(ctx, tx, userID, shown, domain.AuditRealtimeGlucoseView, meta)
	})
	return out, err
}

// rangeTime weighs the readings of patient p in [$4, $5) as ComputeStats does
// (each one stands for the time until the next, up to $9 seconds) and sums
// the time below $7 and above $8 mg/dL. The counts are for readings that all
// share one instant, where the time is zero.
const rangeTime = `
	SELECT count(*)::int AS readings,
	       COALESCE(sum(w), 0)::float8 AS total,
	       COALESCE(sum(w) FILTER (WHERE v < $7), 0)::float8 AS below,
	       COALESCE(sum(w) FILTER (WHERE v > $8), 0)::float8 AS above,
	       count(*) FILTER (WHERE v < $7)::int AS readings_below,
	       count(*) FILTER (WHERE v > $8)::int AS readings_above
	  FROM (SELECT gr.value_mg_dl AS v,
	               LEAST($9::float8, EXTRACT(EPOCH FROM COALESCE(lead(gr.measured_at) OVER (ORDER BY gr.measured_at, gr.value_mg_dl), $5)
	                                                  - gr.measured_at)::float8) AS w
	          FROM glucose_readings gr
	         WHERE gr.patient_id = p.id AND gr.deleted_at IS NULL AND gr.measured_at >= $4 AND gr.measured_at < $5) r`

// ListClinicianPatients returns the patients of the clinician's active
// follow-ups (UC138), those with the most time below range first. It records
// realtime_glucose_view for every patient it returns.
func (s *Store) ListClinicianPatients(ctx context.Context, userID uuid.UUID, q domain.PatientListQuery, now time.Time, meta domain.RequestMeta) ([]domain.ClinicianPatient, error) {
	done, err := s.waitForClinicianList(ctx)
	if err != nil {
		return nil, err
	}
	defer done()
	var out []domain.ClinicianPatient
	err = s.readList(ctx, func(tx pgx.Tx) error {
		rows, err := tx.Query(ctx, `
			SELECT assignment_id, patient_id, full_name, birth_date, diabetes_type, start_date,
			       target_min, target_max, critical_low, critical_high, value_mg_dl, trend, measured_at,
			       readings, total, below, above, readings_below, readings_above, critical_7d, pending, next_consultation
			  FROM (SELECT a.id AS assignment_id, p.id AS patient_id, u.full_name, p.birth_date, d.code AS diabetes_type, a.start_date,
			               p.target_min_mg_dl AS target_min, p.target_max_mg_dl AS target_max,
			               p.critical_low_mg_dl AS critical_low, p.critical_high_mg_dl AS critical_high,
			               g.value_mg_dl, g.trend, g.measured_at, s.*,
			               (SELECT count(*) FROM alerts al WHERE al.patient_id = p.id AND al.severity = 'critical'
			                   AND al.triggered_at >= $3)::int AS critical_7d,
			               (SELECT count(*) FROM alerts al WHERE al.patient_id = p.id AND al.ack_status = 'pending')::int AS pending,
			               (SELECT min(t.scheduled_at) FROM teleconsultations t
			                 WHERE t.assignment_id = a.id AND t.status = 'scheduled' AND t.scheduled_at > $5) AS next_consultation
			          FROM patient_professional_assignments a
			          JOIN health_professionals h ON h.id = a.professional_id AND h.deleted_at IS NULL
			          JOIN patients p ON p.id = a.patient_id AND p.deleted_at IS NULL
			          JOIN users u ON u.id = p.user_id AND u.deleted_at IS NULL
			          JOIN diabetes_types d ON d.id = p.diabetes_type_id
			          LEFT JOIN LATERAL (`+latestGlucose+`) g ON true
			          CROSS JOIN LATERAL (`+rangeTime+`) s
			         WHERE h.user_id = $1 AND a.status = 'active' AND `+nameMatches("$2")+`) f
			 WHERE `+listFilter("$6")+`
			 ORDER BY full_name, assignment_id`,
			userID, q.Name, now.Add(-domain.ClinicianAlertsRange), now.Add(-domain.ClinicianStatsRange), now, q.Filter,
			domain.RangeLow, domain.RangeHigh, domain.SampleWindow.Seconds())
		if err != nil {
			return err
		}
		out, err = pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.ClinicianPatient, error) {
			var p domain.ClinicianPatient
			var t domain.Thresholds
			var value *int
			var trend *string
			var at *time.Time
			var readings, readingsBelow, readingsAbove int
			var total, below, above float64
			err := row.Scan(&p.AssignmentID, &p.PatientID, &p.FullName, &p.BirthDate, &p.DiabetesType, &p.StartDate,
				&t.TargetMin, &t.TargetMax, &t.CriticalLow, &t.CriticalHigh, &value, &trend, &at,
				&readings, &total, &below, &above, &readingsBelow, &readingsAbove,
				&p.CriticalAlerts7d, &p.PendingAlerts, &p.NextConsultationAt)
			p.LatestGlucose = snapshot(value, trend, at, t)
			if readings > 0 {
				if total == 0 {
					total, below, above = float64(readings), float64(readingsBelow), float64(readingsAbove)
				}
				tir, tbr, _ := domain.RangeShares(total, below, above)
				p.TimeInRange, p.TimeBelowRange = &tir, &tbr
			}
			return p, err
		})
		if err != nil {
			return err
		}
		sort.SliceStable(out, func(i, j int) bool { return belowOf(out[i]) > belowOf(out[j]) })
		ids := make([]uuid.UUID, len(out))
		for i, p := range out {
			ids[i] = p.PatientID
		}
		return insertReads(ctx, tx, userID, ids, domain.AuditRealtimeGlucoseView, meta)
	})
	return out, err
}

// belowOf sorts the patients without readings last.
func belowOf(p domain.ClinicianPatient) float64 {
	if p.TimeBelowRange == nil {
		return -1
	}
	return *p.TimeBelowRange
}

// ListCaregivingAlerts returns one page of the alerts of every patient the
// user follows as a caregiver, newest first (UC120). It takes the first page
// of each patient, through the index of their alerts, and then the newest of
// them all. It records realtime_glucose_view for every patient in the page.
func (s *Store) ListCaregivingAlerts(ctx context.Context, userID uuid.UUID, f domain.AlertFilter, meta domain.RequestMeta) ([]domain.FollowedAlert, string, error) {
	afterAt, afterID, err := alertCursor(f.Cursor)
	if err != nil {
		return nil, "", err
	}
	var out []domain.FollowedAlert
	next := ""
	err = s.readList(ctx, func(tx pgx.Tx) error {
		rows, err := tx.Query(ctx, `
			SELECT u.full_name, cl.permission_level, `+alertColumns+`
			  FROM caregiver_links cl
			  JOIN patients p ON p.id = cl.patient_id AND p.deleted_at IS NULL
			  JOIN users u ON u.id = p.user_id AND u.deleted_at IS NULL
			 CROSS JOIN LATERAL (SELECT a.* FROM alerts a WHERE a.patient_id = p.id`+alertPage+`) a`+alertSources+`
			 WHERE cl.caregiver_user_id = $1 AND cl.status = 'active'
			 ORDER BY a.triggered_at DESC, a.id DESC LIMIT $9`,
			userID, f.AckStatus, f.Type, f.Severity, f.From, f.To, afterAt, afterID, f.Limit+1)
		if err != nil {
			return err
		}
		out, err = pgx.CollectRows(rows, func(row pgx.CollectableRow) (domain.FollowedAlert, error) {
			var a domain.FollowedAlert
			err := row.Scan(append([]any{&a.PatientName, &a.PermissionLevel}, alertFields(&a.Alert)...)...)
			return a, err
		})
		if err != nil {
			return err
		}
		if len(out) > f.Limit {
			out = out[:f.Limit]
			last := out[len(out)-1].Alert
			next = encodeCursor(last.TriggeredAt, last.ID.String())
		}
		alerts, patients := make([]domain.Alert, len(out)), make([]uuid.UUID, len(out))
		for i, a := range out {
			alerts[i], patients[i] = a.Alert, a.Alert.PatientID
		}
		if err := withRecipients(ctx, tx, alerts); err != nil {
			return err
		}
		for i := range out {
			out[i].Alert = alerts[i]
		}
		return insertReads(ctx, tx, userID, patients, domain.AuditRealtimeGlucoseView, meta)
	})
	return out, next, err
}

// OpenPatient checks how the user reaches the patient (an active caregiver
// link, an active follow-up of theirs) and, in the same transaction, records
// what the view reads. Without an access that opens the view, ErrNotFound.
func (s *Store) OpenPatient(ctx context.Context, userID, patientID uuid.UUID, view domain.PatientView, meta domain.RequestMeta) (domain.PatientAccess, error) {
	var acc domain.PatientAccess
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var level *string
		var start *time.Time
		err := tx.QueryRow(ctx, `
			SELECT p.id, p.user_id, u.full_name, p.birth_date, p.target_min_mg_dl, p.target_max_mg_dl,
			       p.critical_low_mg_dl, p.critical_high_mg_dl, cl.id, cl.permission_level, f.id, f.start_date
			  FROM patients p
			  JOIN users u ON u.id = p.user_id AND u.deleted_at IS NULL
			  LEFT JOIN caregiver_links cl ON cl.patient_id = p.id AND cl.caregiver_user_id = $2 AND cl.status = 'active'
			  LEFT JOIN LATERAL (
			      SELECT a.id, a.start_date FROM patient_professional_assignments a
			        JOIN health_professionals h ON h.id = a.professional_id AND h.deleted_at IS NULL
			       WHERE a.patient_id = p.id AND a.status = 'active' AND h.user_id = $2) f ON true
			 WHERE p.id = $1 AND p.deleted_at IS NULL`, patientID, userID).
			Scan(&acc.PatientID, &acc.UserID, &acc.FullName, &acc.BirthDate, &acc.TargetMin, &acc.TargetMax,
				&acc.CriticalLow, &acc.CriticalHigh, &acc.LinkID, &level, &acc.AssignmentID, &start)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrNotFound
		}
		if err != nil {
			return err
		}
		if level != nil {
			acc.PermissionLevel = *level
		}
		if start != nil {
			acc.AssignmentStartDate = *start
		}
		operations, err := acc.Open(view)
		if err != nil {
			return err
		}
		for _, op := range operations {
			if err := insertAudit(ctx, tx, audit{actor: &userID, patient: &patientID, operation: op, meta: meta}); err != nil {
				return err
			}
		}
		return nil
	})
	return acc, err
}

// UpdateClinicalNotes replaces the patient's clinical notes, for the
// clinician of an active follow-up (UC048 A1), and records clinical_notes_change.
// Anyone else gets ErrNotFound.
func (s *Store) UpdateClinicalNotes(ctx context.Context, userID, patientID uuid.UUID, notes *string, meta domain.RequestMeta) (*string, time.Time, error) {
	var saved *string
	var updated time.Time
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		err := tx.QueryRow(ctx, `
			UPDATE patients p SET clinical_notes = $3
			 WHERE p.id = $1 AND p.deleted_at IS NULL
			   AND EXISTS (SELECT 1 FROM patient_professional_assignments a
			                 JOIN health_professionals h ON h.id = a.professional_id AND h.deleted_at IS NULL
			                WHERE a.patient_id = p.id AND a.status = 'active' AND h.user_id = $2)
			RETURNING p.clinical_notes, p.updated_at`, patientID, userID, notes).Scan(&saved, &updated)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrNotFound
		}
		if err != nil {
			return err
		}
		return insertAudit(ctx, tx, audit{actor: &userID, patient: &patientID, operation: domain.AuditClinicalNotesChange, meta: meta})
	})
	return saved, updated, err
}

// NextConsultation is the next scheduled consultation of the follow-up, or nil.
func (s *Store) NextConsultation(ctx context.Context, assignmentID uuid.UUID, now time.Time) (*time.Time, error) {
	var next *time.Time
	err := s.pool.QueryRow(ctx, `
		SELECT min(scheduled_at) FROM teleconsultations
		 WHERE assignment_id = $1 AND status = 'scheduled' AND scheduled_at > $2`, assignmentID, now).Scan(&next)
	return next, err
}
