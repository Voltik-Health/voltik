// Package repository is the only layer that talks to PostgreSQL. Every query
// is plain SQL run with pgx as the voltik_api role.
//
// Soft-deleted rows (deleted_at IS NOT NULL) are invisible: every query
// filters them, and the integration tests check it. The one exception is
// FindAccountByIdentity, which must see accounts waiting for erasure to
// answer account_pending_deletion.
package repository

import (
	"context"
	"net/netip"
	"strings"
	"unicode/utf8"

	"github.com/google/uuid"
	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"

	"github.com/voltik/voltik/backend/internal/domain"
)

// Store runs the queries of every service.
type Store struct {
	pool *pgxpool.Pool
	// clinicianLists has a place for each clinician's list that may run at the
	// same time: half the pool. Each one reads 14 days of every patient, and the
	// readings, the alerts and /v1/health must always find a connection.
	clinicianLists chan struct{}
}

func New(pool *pgxpool.Pool) *Store {
	return &Store{pool: pool, clinicianLists: make(chan struct{}, max(1, pool.Config().MaxConns/2))}
}

// Ping checks that the database answers.
func (s *Store) Ping(ctx context.Context) error {
	return s.pool.Ping(ctx)
}

// audit is one row of data_access_audit_log. It is always written in the
// transaction of the operation it records (SRS UC021).
type audit struct {
	actor     *uuid.UUID
	patient   *uuid.UUID
	operation string
	meta      domain.RequestMeta
}

const maxUserAgentLength = 255

// insertAudit records an operation. A read, which always has an actor and a
// patient, goes through insertReads; anything else gets a row of its own.
func insertAudit(ctx context.Context, tx pgx.Tx, a audit) error {
	if domain.AuditIsRead(a.operation) {
		return insertReads(ctx, tx, *a.actor, []uuid.UUID{*a.patient}, a.operation, a.meta)
	}
	ip, userAgent := auditClient(a.meta)
	_, err := tx.Exec(ctx, `
		INSERT INTO data_access_audit_log (actor_user_id, target_patient_id, operation, ip_address, user_agent)
		VALUES ($1, $2, $3, $4, $5)`,
		a.actor, a.patient, a.operation, ip, userAgent)
	return err
}

// insertReads records that the actor read the data of the patients, as one
// view of a list of patients does. A patient the actor already read in the
// same operation, less than domain.AuditReadWindow ago, gets no new row. Two
// reads at the same instant may both add one: no read goes unrecorded.
func insertReads(ctx context.Context, tx pgx.Tx, actor uuid.UUID, patients []uuid.UUID, operation string, meta domain.RequestMeta) error {
	if len(patients) == 0 {
		return nil
	}
	ip, userAgent := auditClient(meta)
	_, err := tx.Exec(ctx, `
		INSERT INTO data_access_audit_log (actor_user_id, target_patient_id, operation, ip_address, user_agent)
		SELECT $1::uuid, p.id, $3::text, $4::inet, $5::text
		  FROM (SELECT DISTINCT unnest($2::uuid[]) AS id) p
		 WHERE NOT EXISTS (
		       SELECT 1 FROM data_access_audit_log l
		        WHERE l.actor_user_id = $1::uuid AND l.target_patient_id = p.id AND l.operation = $3::text
		          AND l.created_at > now() - make_interval(secs => $6))`,
		actor, patients, operation, ip, userAgent, domain.AuditReadWindow.Seconds())
	return err
}

// auditClient is the IP and the user agent of an audit row.
func auditClient(meta domain.RequestMeta) (netip.Addr, *string) {
	ip := meta.IP
	if !ip.IsValid() {
		ip = netip.IPv4Unspecified() // the column is NOT NULL
	}
	var userAgent *string
	if ua := strings.TrimSpace(meta.UserAgent); ua != "" {
		if utf8.RuneCountInString(ua) > maxUserAgentLength {
			ua = string([]rune(ua)[:maxUserAgentLength])
		}
		userAgent = &ua
	}
	return ip, userAgent
}

// ipOrNil returns the IP for a nullable INET column, or nil when it is unknown.
func ipOrNil(ip netip.Addr) any {
	if !ip.IsValid() {
		return nil
	}
	return ip
}
