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

// The company licence (UC034, UC035).

// contractInForce says whether the licences of company o count on the day $2
// (Lisbon): the company is active and its contract has started and not ended.
const contractInForce = `(o.status = 'active' AND o.deleted_at IS NULL AND o.contract_start_date <= $2 AND o.contract_end_date >= $2)`

// RedeemCompanyCode gives the patient the licence of a company code (UC034).
// code is in upper case; the lookup ignores the case the code was stored in.
// The company is locked before the code, as when the company changes its
// codes, so the two never block each other. The seat-limit trigger checks the
// company again when the code is marked used.
func (s *Store) RedeemCompanyCode(ctx context.Context, patientID uuid.UUID, code string, today time.Time) error {
	return database.WithTx(ctx, s.pool, func(tx pgx.Tx) error {
		var licensed bool
		if err := tx.QueryRow(ctx, `SELECT EXISTS (SELECT 1 FROM company_invite_codes WHERE used_by_patient_id = $1)`,
			patientID).Scan(&licensed); err != nil {
			return err
		}
		if licensed {
			return domain.ErrAlreadyLicensed
		}
		var codeID uuid.UUID
		var usable bool
		err := tx.QueryRow(ctx, `
			SELECT c.id, c.status = 'available' AND c.expires_at > now() AND `+contractInForce+`
			  FROM company_invite_codes c JOIN organizations o ON o.id = c.organization_id
			 WHERE upper(c.code) = $1 AND c.status <> 'revoked'
			   FOR UPDATE OF o, c`, code, today).Scan(&codeID, &usable)
		if errors.Is(err, pgx.ErrNoRows) {
			return domain.ErrCodeNotFound
		}
		if err != nil {
			return err
		}
		if !usable {
			return domain.ErrCodeUnavailable
		}
		_, err = tx.Exec(ctx, `
			UPDATE company_invite_codes SET status = 'used', used_at = now(), used_by_patient_id = $2
			 WHERE id = $1`, codeID, patientID)
		switch {
		case database.IsUniqueViolation(err, "uq_company_invite_patient"):
			return domain.ErrAlreadyLicensed
		case database.IsCheckViolation(err, "organization_inactive"), database.IsCheckViolation(err, "seat_limit_reached"):
			return domain.ErrCodeUnavailable
		}
		return err
	})
}

// License returns the patient's company licence and the active subscription
// that covers the patient, and works out the plan in force (UC035). The free
// plan is no subscription, even when a row says so.
func (s *Store) License(ctx context.Context, patientID uuid.UUID, today time.Time) (domain.License, error) {
	var freeLabel string
	var individualRank int
	var companyName *string
	var contractEnd, activatedAt *time.Time
	var companyActive *bool
	var planCode, planLabel, status *string
	var planRank *int
	var endAt *time.Time
	err := s.pool.QueryRow(ctx, `
		SELECT fp.label, ip.sort_order,
		       co.company_name, co.contract_end_date, co.used_at, co.active,
		       su.code, su.label, su.sort_order, su.status, su.end_at
		  FROM subscription_plans fp
		  JOIN subscription_plans ip ON ip.code = 'premium_individual'
		  LEFT JOIN LATERAL (
		       SELECT o.company_name, o.contract_end_date, c.used_at, `+contractInForce+` AS active
		         FROM company_invite_codes c JOIN organizations o ON o.id = c.organization_id
		        WHERE c.used_by_patient_id = $1) co ON true
		  LEFT JOIN LATERAL (
		       SELECT sp.code, sp.label, sp.sort_order, s.status, s.end_at
		         FROM subscription_beneficiaries b
		         JOIN b2c_subscriptions s ON s.id = b.subscription_id
		         JOIN subscription_plans sp ON sp.id = s.plan_id
		        WHERE b.patient_id = $1 AND b.removed_at IS NULL AND sp.code <> 'free'
		          AND s.status = 'active' AND (s.end_at IS NULL OR s.end_at > now())
		        ORDER BY sp.sort_order DESC LIMIT 1) su ON true
		 WHERE fp.code = 'free'`, patientID, today).
		Scan(&freeLabel, &individualRank, &companyName, &contractEnd, &activatedAt, &companyActive,
			&planCode, &planLabel, &planRank, &status, &endAt)
	if err != nil {
		return domain.License{}, err
	}
	var company *domain.CompanyLicense
	if companyName != nil {
		company = &domain.CompanyLicense{CompanyName: *companyName, ContractEndDate: *contractEnd, ActivatedAt: *activatedAt,
			Active: *companyActive}
	}
	var sub *domain.SubscriptionSummary
	if planCode != nil {
		sub = &domain.SubscriptionSummary{PlanCode: *planCode, PlanLabel: *planLabel, PlanRank: *planRank, Status: *status, EndAt: endAt}
	}
	return domain.LicenseOf(company, sub, freeLabel, individualRank), nil
}
