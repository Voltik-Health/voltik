package domain

import "testing"

func TestLicenseOf(t *testing.T) {
	active := &CompanyLicense{CompanyName: "Transportes Atlântico, S.A.", Active: true}
	ended := &CompanyLicense{CompanyName: "Transportes Atlântico, S.A.", Active: false}
	individual := &SubscriptionSummary{PlanCode: "premium_individual", PlanLabel: "Plano Premium Individual", PlanRank: 2}
	family := &SubscriptionSummary{PlanCode: "premium_family", PlanLabel: "Plano Premium Familiar", PlanRank: 3}
	for _, c := range []struct {
		name          string
		company       *CompanyLicense
		sub           *SubscriptionSummary
		source, label string
	}{
		{"nothing", nil, nil, LicenseFree, "Plano Gratuito"},
		{"company", active, nil, LicenseCompany, CompanyPlanLabel},
		{"ended company", ended, nil, LicenseFree, "Plano Gratuito"},
		{"subscription", nil, family, LicenseSubscription, "Plano Premium Familiar"},
		{"tie goes to the company", active, individual, LicenseCompany, CompanyPlanLabel},
		{"the higher plan wins", active, family, LicenseSubscription, "Plano Premium Familiar"},
		{"ended company and subscription", ended, individual, LicenseSubscription, "Plano Premium Individual"},
	} {
		l := LicenseOf(c.company, c.sub, "Plano Gratuito", 2)
		if l.Source != c.source || l.PlanLabel != c.label || l.Company != c.company || l.Subscription != c.sub {
			t.Errorf("%s: %+v", c.name, l)
		}
	}
}

func TestNormalizeCompanyCode(t *testing.T) {
	if got := NormalizeCompanyCode("  atlantico-7f3k9q "); got != "ATLANTICO-7F3K9Q" {
		t.Errorf("got %q", got)
	}
}
