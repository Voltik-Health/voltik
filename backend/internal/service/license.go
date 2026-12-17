package service

import (
	"context"
	"errors"

	"github.com/voltik/voltik/backend/internal/domain"
)

// --- The company licence (UC034, UC035) -------------------------------------------

// License says where the patient's access comes from.
func (c *Care) License(ctx context.Context, a domain.Account) (domain.License, error) {
	pid, err := patientOf(a)
	if err != nil {
		return domain.License{}, err
	}
	return c.store.License(ctx, pid, domain.LisbonDate(c.now()))
}

// RedeemCode gives the patient the licence of a company code. Unknown and
// unusable codes count as wrong codes: 10 in an hour answer 429 (UC034 A4).
func (c *Care) RedeemCode(ctx context.Context, a domain.Account, code string) (domain.License, error) {
	pid, err := patientOf(a)
	if err != nil {
		return domain.License{}, err
	}
	code = domain.NormalizeCompanyCode(code)
	if code == "" {
		return domain.License{}, domain.Invalid("code", "must not be blank")
	}
	if err := c.checkFailedCodes(ctx, a.ID, domain.CodeKindCompanyLicence); err != nil {
		return domain.License{}, err
	}
	err = c.store.RedeemCompanyCode(ctx, pid, code, domain.LisbonDate(c.now()))
	if errors.Is(err, domain.ErrCodeNotFound) || errors.Is(err, domain.ErrCodeUnavailable) {
		return domain.License{}, c.failedCode(ctx, a.ID, domain.CodeKindCompanyLicence, err)
	}
	if err != nil {
		return domain.License{}, err
	}
	return c.store.License(ctx, pid, domain.LisbonDate(c.now()))
}
