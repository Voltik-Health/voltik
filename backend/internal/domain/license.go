package domain

import (
	"errors"
	"strings"
	"time"
)

// The company licence and the plan in force (UC034, UC035).

// Where the plan in force comes from (LicenseSource in the contract).
const (
	LicenseFree         = "free"
	LicenseCompany      = "company"
	LicenseSubscription = "subscription"
)

// CompanyPlanLabel names the plan a company licence gives. Next to a
// subscription it counts as Premium Individual.
const CompanyPlanLabel = "Plano Empresarial"

var (
	// ErrCodeNotFound is also the answer for a revoked code, so codes cannot
	// be found out (UC034 A1).
	ErrCodeNotFound    = errors.New("no company code matches")
	ErrCodeUnavailable = errors.New("the company code was used or expired, or the company's contract is not in force")
	ErrAlreadyLicensed = errors.New("the patient already redeemed a company code")
)

// NormalizeCompanyCode trims the code and puts it in upper case, because case
// does not matter (UC034). Company codes keep their dashes
// ("ATLANTICO-7F3K9Q"), unlike the care invite codes.
func NormalizeCompanyCode(code string) string { return strings.ToUpper(strings.TrimSpace(code)) }

// CompanyLicense is the company code the patient redeemed.
type CompanyLicense struct {
	CompanyName     string
	ContractEndDate time.Time
	ActivatedAt     time.Time
	Active          bool // the company is active and its contract is in force
}

// SubscriptionSummary is the active subscription that covers the patient.
type SubscriptionSummary struct {
	PlanCode  string
	PlanLabel string
	PlanRank  int // subscription_plans.sort_order: free 1, individual 2, family 3
	Status    string
	EndAt     *time.Time
}

// License is where the patient's access comes from (UC035).
type License struct {
	Source       string
	PlanLabel    string
	Company      *CompanyLicense
	Subscription *SubscriptionSummary
}

// LicenseOf works out the plan in force. A company licence that still counts
// ranks as Premium Individual (individualRank); the higher plan wins, and on a
// tie the company licence. Without either, the plan is the free one.
func LicenseOf(company *CompanyLicense, sub *SubscriptionSummary, freeLabel string, individualRank int) License {
	l := License{Source: LicenseFree, PlanLabel: freeLabel, Company: company, Subscription: sub}
	switch {
	case company != nil && company.Active && (sub == nil || sub.PlanRank <= individualRank):
		l.Source, l.PlanLabel = LicenseCompany, CompanyPlanLabel
	case sub != nil:
		l.Source, l.PlanLabel = LicenseSubscription, sub.PlanLabel
	}
	return l
}
