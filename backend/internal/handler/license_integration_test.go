package handler_test

import (
	"strconv"
	"testing"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
)

// The company licence (DVT-87).

const (
	atlantico = "00000000-0000-4000-8000-0000000000a1"
	norte     = "00000000-0000-4000-8000-0000000000a2" // suspended
	sul       = "00000000-0000-4000-8000-0000000000a3" // its contract starts in two days
)

func TestCompanyLicense(t *testing.T) {
	api := newFullAPI(t)
	manuel := signUpPatient(t, api, "manuel", "1968-03-02")
	joana := signUpPatient(t, api, "joana", "1990-05-01")
	ana, _ := signIn(t, api, "ana")
	pid := patientID(manuel)
	joanaID := joana.must(200, "GET", "/v1/me", "")["id"].(string)
	const path = "/v1/me/license"

	dbtest.Exec(t, `
		INSERT INTO organizations (id, company_name, tax_id, seat_count, contract_start_date, contract_end_date) VALUES
		    ($1, 'Transportes Atlântico, S.A.', '500000001', 5, current_date - 30, current_date + 300),
		    ($2, 'Pastelaria Norte, Lda.', '500000002', 5, current_date - 30, current_date + 300)`, atlantico, norte)
	dbtest.Exec(t, `
		INSERT INTO company_invite_codes (organization_id, code, status, expires_at, created_at) VALUES
		    ($1, 'ATLANTICO-7F3K9Q', 'available', now() + interval '30 days', now()),
		    ($1, 'ATLANTICO-2W6N8R', 'available', now() + interval '30 days', now()),
		    ($1, 'ATLANTICO-REVOKE', 'revoked', now() + interval '30 days', now()),
		    ($1, 'ATLANTICO-OLD', 'available', now() - interval '1 day', now() - interval '2 days'),
		    ($2, 'NORTE-2B8D4H', 'available', now() + interval '30 days', now())`, atlantico, norte)
	dbtest.Exec(t, `UPDATE organizations SET status = 'suspended' WHERE id = $1`, norte)

	// Without a code or a subscription, the plan is the free one.
	if l := manuel.must(200, "GET", path, ""); l["source"] != "free" || l["plan_label"] != "Plano Gratuito" ||
		l["company"] != nil || l["subscription"] != nil {
		t.Fatalf("free: %v", l)
	}

	// Case does not matter.
	l := manuel.must(200, "POST", path, `{"code":" atlantico-7f3k9q "}`)
	if l["source"] != "company" || l["plan_label"] != "Plano Empresarial" || field(l["company"], "active") != true ||
		field(l["company"], "company_name") != "Transportes Atlântico, S.A." || field(l["company"], "activated_at") == nil {
		t.Fatalf("licence: %v", l)
	}
	if n := dbtest.Count(t, `SELECT count(*) FROM company_invite_codes
		WHERE code = 'ATLANTICO-7F3K9Q' AND status = 'used' AND used_by_patient_id = $1 AND used_at IS NOT NULL`, pid); n != 1 {
		t.Fatal("the code is the patient's")
	}
	expectCode(t, manuel, 409, "already_licensed", "POST", path, `{"code":"ATLANTICO-2W6N8R"}`)

	// Unknown and revoked codes get the same answer; used and expired codes,
	// and the codes of a suspended company, cannot be used.
	expectCode(t, joana, 404, "code_not_found", "POST", path, `{"code":"ATLANTICO-XXXXXX"}`)
	expectCode(t, joana, 404, "code_not_found", "POST", path, `{"code":"atlantico-revoke"}`)
	expectCode(t, joana, 409, "code_unavailable", "POST", path, `{"code":"ATLANTICO-7F3K9Q"}`)
	expectCode(t, joana, 409, "code_unavailable", "POST", path, `{"code":"ATLANTICO-OLD"}`)
	expectCode(t, joana, 409, "code_unavailable", "POST", path, `{"code":"NORTE-2B8D4H"}`)
	expectCode(t, joana, 400, "validation_failed", "POST", path, `{"code":"  "}`)
	expectCode(t, ana, 404, "patient_profile_not_found", "POST", path, `{"code":"ATLANTICO-2W6N8R"}`)
	expectCode(t, ana, 404, "patient_profile_not_found", "GET", path, "")

	// 10 wrong codes in an hour block even a good one until the hour has passed.
	if n := dbtest.Count(t, `SELECT count(*) FROM failed_code_attempts WHERE user_id = $1 AND code_kind = 'company_licence'`, joanaID); n != 5 {
		t.Fatalf("wrong codes = %d, want 5", n)
	}
	for i := range 5 {
		expectCode(t, joana, 404, "code_not_found", "POST", path, `{"code":"WRONG-`+strconv.Itoa(i)+`"}`)
	}
	expectCode(t, joana, 429, "rate_limited", "POST", path, `{"code":"ATLANTICO-2W6N8R"}`)
	dbtest.Exec(t, `UPDATE failed_code_attempts SET attempted_at = attempted_at - interval '1 hour' WHERE user_id = $1`, joanaID)
	if l := joana.must(200, "POST", path, `{"code":"ATLANTICO-2W6N8R"}`); l["source"] != "company" {
		t.Fatalf("after the hour: %v", l)
	}

	// Not before the contract starts, and codes that differ only in case are
	// the same one.
	dbtest.Exec(t, `INSERT INTO organizations (id, company_name, tax_id, contract_start_date, contract_end_date)
		VALUES ($1, 'Hotel Sul, S.A.', '500000003', current_date + 2, current_date + 300)`, sul)
	dbtest.Exec(t, `INSERT INTO company_invite_codes (organization_id, code, expires_at) VALUES ($1, 'Sul-5T9V2C', now() + interval '30 days')`, sul)
	rosa := signUpPatient(t, api, "rosa", "1955-07-19")
	expectCode(t, rosa, 409, "code_unavailable", "POST", path, `{"code":"SUL-5T9V2C"}`)
	if n := dbtest.Count(t, `
		WITH again AS (INSERT INTO company_invite_codes (organization_id, code, expires_at)
		               VALUES ($1, 'SUL-5t9v2c', now() + interval '30 days') ON CONFLICT DO NOTHING RETURNING id)
		SELECT count(*) FROM again`, sul); n != 0 {
		t.Fatal("two codes that differ only in case")
	}
	dbtest.Exec(t, `UPDATE organizations SET contract_start_date = current_date - 2 WHERE id = $1`, sul)
	if l := rosa.must(200, "POST", path, `{"code":"sul-5T9V2C"}`); l["source"] != "company" {
		t.Fatalf("once the contract starts: %v", l)
	}
	dbtest.Exec(t, `UPDATE organizations SET contract_start_date = current_date + 2 WHERE id = $1`, sul)
	if l := rosa.must(200, "GET", path, ""); l["source"] != "free" || field(l["company"], "active") != false {
		t.Fatalf("a contract that has not started does not count: %v", l)
	}

	// A row of the free plan is not a subscription.
	dbtest.Exec(t, `
		WITH s AS (INSERT INTO b2c_subscriptions (payer_user_id, plan_id, monthly_price)
		           SELECT user_id, (SELECT id FROM subscription_plans WHERE code = 'free'), 0 FROM patients WHERE id = $1 RETURNING id)
		INSERT INTO subscription_beneficiaries (subscription_id, patient_id) SELECT id, $1 FROM s`, patientID(rosa))
	if l := rosa.must(200, "GET", path, ""); l["source"] != "free" || l["subscription"] != nil {
		t.Fatalf("the free plan: %v", l)
	}

	// The higher plan wins; on a tie, the company licence.
	dbtest.Exec(t, `
		WITH s AS (INSERT INTO b2c_subscriptions (payer_user_id, plan_id, monthly_price)
		           SELECT user_id, 2, 9.99 FROM patients WHERE id = $1 RETURNING id)
		INSERT INTO subscription_beneficiaries (subscription_id, patient_id) SELECT id, $1 FROM s`, pid)
	if l := manuel.must(200, "GET", path, ""); l["source"] != "company" || field(l["subscription"], "plan_code") != "premium_individual" {
		t.Fatalf("tie: %v", l)
	}
	mine := `payer_user_id = (SELECT user_id FROM patients WHERE id = $1)`
	dbtest.Exec(t, `UPDATE b2c_subscriptions SET plan_id = 3 WHERE `+mine, pid)
	if l := manuel.must(200, "GET", path, ""); l["source"] != "subscription" || l["plan_label"] != "Plano Premium Familiar" ||
		field(l["company"], "active") != true {
		t.Fatalf("family: %v", l)
	}

	// The company licence stops counting when the contract ends, and so does
	// a cancelled subscription.
	dbtest.Exec(t, `UPDATE b2c_subscriptions SET status = 'cancelled', end_at = now() WHERE `+mine, pid)
	dbtest.Exec(t, `UPDATE organizations SET contract_end_date = current_date - 1 WHERE id = $1`, atlantico)
	if l := manuel.must(200, "GET", path, ""); l["source"] != "free" || l["plan_label"] != "Plano Gratuito" ||
		field(l["company"], "active") != false || l["subscription"] != nil {
		t.Fatalf("ended: %v", l)
	}
}
