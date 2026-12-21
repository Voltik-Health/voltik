package domain

import "net/netip"

// Identity providers, as in identity_providers.code.
const (
	ProviderGoogle    = "google"
	ProviderMicrosoft = "microsoft"
	ProviderApple     = "apple"
	ProviderFacebook  = "facebook"
)

// Identity is who an identity provider says the user is, after the API
// checked the provider's token.
type Identity struct {
	Provider string
	Subject  string  // the provider's stable user id ("sub")
	Email    *string // only when the provider verified it
	FullName string  // empty when the provider shared none
	PhotoURL *string
}

// RequestMeta is where a request came from, for consents and the audit log.
type RequestMeta struct {
	IP        netip.Addr
	UserAgent string
}

// Operations written to data_access_audit_log (SRS UC021).
const (
	AuditConsentGranted         = "consent_granted"
	AuditConsentRevoked         = "consent_revoked"
	AuditAccountDeletionRequest = "account_deletion_requested"
	AuditReportPDFExport        = "report_pdf_export"
	AuditFoodDiaryView          = "food_diary_view"

	// The care team (DVT-87). A read of a patient's data by a caregiver or a
	// clinician is recorded in the same transaction as the access check.
	AuditCaregiverRevoked     = "caregiver_revoked"
	AuditRealtimeGlucoseView  = "realtime_glucose_view"
	AuditReportView           = "report_view"
	AuditClinicalNotesChange  = "clinical_notes_change"
	AuditEmergencyContactView = "emergency_contacts_view"
	AuditAlertAcknowledged    = "alert_acknowledged" // by a caregiver
	AuditAlertClosed          = "alert_closed"       // by a caregiver
)
