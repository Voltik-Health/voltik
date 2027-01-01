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

// Connected accounts (UC082): external_data_connections, one live row per
// patient and provider. Every token here is already encrypted.

// accountFed is true for the device d when a connected account feeds it.
const accountFed = `EXISTS (SELECT 1 FROM external_data_connections c WHERE c.device_id = d.id AND c.deleted_at IS NULL)`

const connectionColumns = `c.id, c.patient_id, c.device_id, c.access_token, c.refresh_token, c.expires_at, c.last_reading_at, c.last_synced_at`

func scanConnection(row pgx.Row) (domain.AccountConnection, error) {
	var c domain.AccountConnection
	err := row.Scan(&c.ID, &c.PatientID, &c.DeviceID, &c.Tokens.Access, &c.Tokens.Refresh, &c.Tokens.ExpiresAt, &c.LastReadingAt, &c.LastSyncedAt)
	if errors.Is(err, pgx.ErrNoRows) {
		return c, domain.ErrNotFound
	}
	return c, err
}

// endConnection ends the account that feeds a device, if there is one, and forgets its tokens.
func endConnection(ctx context.Context, tx pgx.Tx, deviceID uuid.UUID) error {
	_, err := tx.Exec(ctx, `
		UPDATE external_data_connections
		   SET deleted_at = now(), access_token = NULL, refresh_token = NULL, expires_at = NULL
		 WHERE device_id = $1 AND deleted_at IS NULL`, deviceID)
	return err
}

// ConnectAccount saves the tokens of an account the patient has just allowed,
// to be synced at once. The first time it adds a sensor with the name of the
// provider. Another sensor in use is replaced, or answers
// ErrActiveSensorExists when replace is false. Who connects again keeps the
// sensor but gets a new connection, which starts with the last 30 days: it may
// be another account.
func (s *Store) ConnectAccount(ctx context.Context, patientID uuid.UUID, provider, brandModel string, t domain.SealedTokens, replace bool) (domain.Device, error) {
	var out domain.Device
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		if err := lockPatient(ctx, tx, patientID); err != nil {
			return err
		}
		var deviceID uuid.UUID
		err := tx.QueryRow(ctx, `
			UPDATE external_data_connections
			   SET deleted_at = now(), access_token = NULL, refresh_token = NULL, expires_at = NULL
			 WHERE patient_id = $1 AND provider = $2 AND deleted_at IS NULL RETURNING device_id`,
			patientID, provider).Scan(&deviceID)
		switch {
		case err == nil:
			if _, err := tx.Exec(ctx, `
				UPDATE alerts SET ack_status = 'resolved', acknowledged_at = GREATEST(now(), triggered_at),
				       resolution_notes = 'A conta foi ligada outra vez.', next_escalation_at = NULL
				 WHERE device_id = $1 AND alert_type = 'sensor_disconnected' AND ack_status = 'pending'`, deviceID); err != nil {
				return err
			}
		case errors.Is(err, pgx.ErrNoRows):
			if deviceID, err = addAccountSensor(ctx, tx, patientID, brandModel, replace); err != nil {
				return err
			}
		default:
			return err
		}
		if _, err := tx.Exec(ctx, `
			INSERT INTO external_data_connections (patient_id, device_id, provider, access_token, refresh_token, expires_at)
			VALUES ($1, $2, $3, $4, $5, $6)`, patientID, deviceID, provider, t.Access, t.Refresh, t.ExpiresAt); err != nil {
			return err
		}
		// Not warming up: what the account has was already measured.
		if _, err := tx.Exec(ctx, `UPDATE devices SET connection_status = 'active' WHERE id = $1`, deviceID); err != nil {
			return err
		}
		out, err = scanDevice(tx.QueryRow(ctx, `SELECT `+deviceColumns+deviceFrom+` WHERE d.id = $1`, deviceID))
		return err
	})
	return out, err
}

func addAccountSensor(ctx context.Context, tx pgx.Tx, patientID uuid.UUID, brandModel string, replace bool) (uuid.UUID, error) {
	const inUse = `
		  FROM device_types dt
		 WHERE dt.id = d.device_type_id AND dt.code = 'cgm_sensor' AND d.patient_id = $1 AND d.deleted_at IS NULL
		   AND d.connection_status IN ('active', 'warming_up', 'disconnected')`
	tag, err := tx.Exec(ctx, `UPDATE devices d SET connection_status = 'replaced', nightscout_secret_hash = NULL`+inUse, patientID)
	if err != nil {
		return uuid.Nil, err
	}
	if tag.RowsAffected() > 0 && !replace {
		return uuid.Nil, domain.ErrActiveSensorExists // the transaction undoes the update
	}
	d, err := insertDevice(ctx, tx, domain.Device{PatientID: patientID, DeviceType: domain.DeviceCGM, BrandModel: brandModel})
	return d.ID, err
}

// ClaimConnection takes one account whose sync is due and sets the next one,
// so no other instance takes it meanwhile. ErrNotFound means none is due.
// Accounts waiting for deletion and suspended ones are left alone.
func (s *Store) ClaimConnection(ctx context.Context, provider string, now, next time.Time) (domain.AccountConnection, error) {
	return scanConnection(s.pool.QueryRow(ctx, `
		UPDATE external_data_connections c SET next_sync_at = $3
		 WHERE c.id = (
		     SELECT x.id FROM external_data_connections x
		       JOIN patients p ON p.id = x.patient_id AND p.deleted_at IS NULL
		       JOIN users u ON u.id = p.user_id AND u.deleted_at IS NULL AND u.account_status = 'active'
		      WHERE x.provider = $1 AND x.deleted_at IS NULL AND x.refresh_token IS NOT NULL AND x.next_sync_at <= $2
		      ORDER BY x.next_sync_at LIMIT 1 FOR UPDATE OF x SKIP LOCKED)
		RETURNING `+connectionColumns, provider, now, next))
}

// RenewTokens changes the tokens of a connection. It answers false, and
// changes nothing, when they are no longer the ones in old: the patient ended
// the connection or connected the account again meanwhile.
func (s *Store) RenewTokens(ctx context.Context, connectionID uuid.UUID, old, renewed domain.SealedTokens) (bool, error) {
	tag, err := s.pool.Exec(ctx, `
		UPDATE external_data_connections SET access_token = $3, refresh_token = $4, expires_at = $5
		 WHERE id = $1 AND refresh_token = $2 AND deleted_at IS NULL`,
		connectionID, old.Refresh, renewed.Access, renewed.Refresh, renewed.ExpiresAt)
	return tag.RowsAffected() > 0, err
}

// LoseAuthorisation forgets the tokens that the provider no longer accepts,
// marks the sensor disconnected and warns the patient (UC082 A2), all or
// nothing. Like RenewTokens, it only does it while the tokens are these.
func (s *Store) LoseAuthorisation(ctx context.Context, c domain.AccountConnection, now time.Time) (bool, error) {
	lost := false
	err := database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		if err := lockPatient(ctx, tx, c.PatientID); err != nil {
			return err
		}
		tag, err := tx.Exec(ctx, `
			UPDATE external_data_connections SET access_token = NULL, refresh_token = NULL, expires_at = NULL
			 WHERE id = $1 AND refresh_token = $2 AND deleted_at IS NULL`, c.ID, c.Tokens.Refresh)
		if err != nil || tag.RowsAffected() == 0 {
			return err
		}
		if _, err := tx.Exec(ctx, `UPDATE devices SET connection_status = 'disconnected' WHERE id = $1`, c.DeviceID); err != nil {
			return err
		}
		lost = true
		_, _, err = raiseAlert(ctx, tx, domain.AccountDisconnectedAlert(c.PatientID, c.DeviceID, now), now)
		return err
	})
	return lost && err == nil, err
}

// SaveSync records that the provider answered, and the newest reading it gave.
// An account that had stopped (DisconnectSilentSensors) is working again.
func (s *Store) SaveSync(ctx context.Context, connectionID uuid.UUID, lastReadingAt *time.Time) error {
	_, err := s.pool.Exec(ctx, `
		WITH synced AS (
		    UPDATE external_data_connections SET last_synced_at = now(), last_reading_at = GREATEST(last_reading_at, $2)
		     WHERE id = $1 AND deleted_at IS NULL AND refresh_token IS NOT NULL RETURNING device_id),
		back AS (
		    UPDATE devices d SET last_synced_at = GREATEST(now(), d.last_synced_at),
		           connection_status = CASE d.connection_status WHEN 'disconnected' THEN 'active' ELSE d.connection_status END
		      FROM synced WHERE d.id = synced.device_id RETURNING d.id)
		UPDATE alerts a SET ack_status = 'resolved', acknowledged_at = GREATEST(now(), a.triggered_at),
		       resolution_notes = 'A conta voltou a dar os valores.', next_escalation_at = NULL
		  FROM back WHERE a.device_id = back.id AND a.alert_type = 'sensor_disconnected' AND a.ack_status = 'pending'`, connectionID, lastReadingAt)
	return err
}

// IngestHistory stores readings that arrive hours after they were measured,
// and returns how many were new. No alert and no forecast come from them.
//
// Another source may already have given the same moments (a phone that reads
// the sensor itself, Health Connect): a reading within 2 minutes of one of
// another sensor source is left out, or the statistics would count it twice.
// The impact of a meal is computed again once there are readings from after its
// two hours: when they ended there were none, or only some. The two hours may
// end between the readings of one sync and the next, or get a late one in the middle.
func (s *Store) IngestHistory(ctx context.Context, patientID uuid.UUID, in []domain.ReadingInput) (int, error) {
	if len(in) == 0 {
		return 0, nil
	}
	keys, times := make([]string, len(in)), make([]time.Time, len(in))
	for i, r := range in {
		keys[i], times[i] = r.IdempotencyKey, r.MeasuredAt
	}
	rows, err := s.pool.Query(ctx, `
		SELECT u.key FROM unnest($2::text[], $3::timestamptz[]) AS u(key, at)
		 WHERE EXISTS (SELECT 1 FROM glucose_readings gr
		                WHERE gr.patient_id = $1 AND gr.deleted_at IS NULL AND gr.source <> 'manual_fingerstick'
		                  AND gr.measured_at BETWEEN u.at - interval '2 minutes' AND u.at + interval '2 minutes'
		                  AND left(gr.idempotency_key, 7) IS DISTINCT FROM left(u.key, 7))`, patientID, keys, times)
	if err != nil {
		return 0, err
	}
	covered, err := pgx.CollectRows(rows, pgx.RowTo[string])
	if err != nil {
		return 0, err
	}
	skip := map[string]bool{}
	for _, k := range covered {
		skip[k] = true
	}
	kept := make([]domain.ReadingInput, 0, len(in))
	for _, r := range in {
		if !skip[r.IdempotencyKey] {
			kept = append(kept, r)
		}
	}
	_, inserted, err := s.IngestGlucose(ctx, patientID, kept)
	if err != nil || len(inserted) == 0 {
		return 0, err
	}
	first, last := inserted[0].MeasuredAt, inserted[0].MeasuredAt
	for _, r := range inserted {
		if r.MeasuredAt.Before(first) {
			first = r.MeasuredAt
		}
		if r.MeasuredAt.After(last) {
			last = r.MeasuredAt
		}
	}
	_, err = s.pool.Exec(ctx, `
		WITH here AS (
		    SELECT COALESCE(max(measured_at) FILTER (WHERE measured_at < $2), $2) AS before, max(measured_at) AS newest
		      FROM glucose_readings WHERE patient_id = $1 AND deleted_at IS NULL AND source <> 'manual_fingerstick')
		UPDATE meals SET postprandial_computed_at = NULL FROM here
		 WHERE patient_id = $1 AND status = 'eaten' AND deleted_at IS NULL
		   AND postprandial_computed_at IS NOT NULL
		   AND eaten_at > here.before - interval '2 hours' AND eaten_at <= here.newest - interval '2 hours'
		   AND eaten_at <= $3::timestamptz + interval '30 minutes' -- a value from just before the meal counts too
		   AND eaten_at > now() - interval '30 days' -- older ones are not computed any more (MealsDueForImpact)`,
		patientID, first, last)
	return len(inserted), err
}
