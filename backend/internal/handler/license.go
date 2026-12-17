package handler

import (
	"context"

	"github.com/voltik/voltik/backend/internal/api"
	"github.com/voltik/voltik/backend/internal/domain"
)

// --- The company licence (DVT-87) ------------------------------------------------

func toLicense(l domain.License) api.License {
	var company *api.CompanyLicense
	if c := l.Company; c != nil {
		company = &api.CompanyLicense{CompanyName: c.CompanyName, ContractEndDate: dateOf(c.ContractEndDate),
			ActivatedAt: c.ActivatedAt.UTC(), Active: c.Active}
	}
	var sub *api.SubscriptionSummary
	if s := l.Subscription; s != nil {
		sub = &api.SubscriptionSummary{PlanCode: s.PlanCode, PlanLabel: s.PlanLabel,
			Status: api.SubscriptionSummaryStatus(s.Status), EndAt: nullableOf(utc(s.EndAt))}
	}
	return api.License{Source: api.LicenseSource(l.Source), PlanLabel: l.PlanLabel,
		Company: nullableOf(company), Subscription: nullableOf(sub)}
}

func (s *Server) GetLicense(ctx context.Context, _ api.GetLicenseRequestObject) (api.GetLicenseResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	l, err := s.care.License(ctx, a)
	if err != nil {
		return nil, err
	}
	return api.GetLicense200JSONResponse(toLicense(l)), nil
}

func (s *Server) RedeemLicense(ctx context.Context, req api.RedeemLicenseRequestObject) (api.RedeemLicenseResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if req.Body == nil {
		return nil, noBody()
	}
	l, err := s.care.RedeemCode(ctx, a, req.Body.Code)
	if err != nil {
		return nil, err
	}
	return api.RedeemLicense200JSONResponse(toLicense(l)), nil
}
