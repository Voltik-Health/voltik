package domain

import (
	"errors"
	"fmt"
	"io"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/google/uuid"
)

// The care team (DVT-87): the caregivers and clinicians a patient links with
// single-use codes (SRS UC055–UC067, UC138–UC140).

// Invite types (care_invites.invite_type).
const (
	InviteCaregiver    = "caregiver"
	InviteProfessional = "health_professional"
)

// Invite rules (UC055, UC056, UC061).
const (
	InviteValidity    = 72 * time.Hour
	MaxPendingInvites = 10
	// InviteCodeAlphabet has no characters that are easy to confuse (0/O, 1/I).
	// It has 32 characters, so a random byte maps to one without bias.
	InviteCodeAlphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
	InviteCodeLength   = 8
	// InviteCodeTries is how many codes are drawn before giving up, when each
	// one is already taken by another pending invite.
	InviteCodeTries = 5
)

// Wrong codes (UC034 A4): 10 of a kind in an hour block that kind for the
// rest of the hour, so codes cannot be guessed (failed_code_attempts.code_kind).
const (
	CodeKindCareInvite     = "care_invite"
	CodeKindCompanyLicence = "company_licence"
	MaxFailedCodes         = 10
	FailedCodeWindow       = time.Hour
)

// Caregiver link states (caregiver_links.status) and follow-up states
// (patient_professional_assignments.status).
const (
	LinkActive  = "active"
	LinkRevoked = "revoked"

	AssignmentActive      = "active"
	AssignmentCompleted   = "completed"
	AssignmentTransferred = "transferred"
)

// CodeAttemptAllowed checks the limit before one more code is tried: n codes
// were tried in the last hour, the first of them at oldest. At the limit it
// is a RateLimitError, until that one is an hour old.
func CodeAttemptAllowed(n int, oldest *time.Time, now time.Time) error {
	if n < MaxFailedCodes || oldest == nil {
		return nil
	}
	return RateLimited("Too many wrong codes. Try again later.", max(oldest.Add(FailedCodeWindow).Sub(now), time.Second))
}

const maxRelationshipLength = 50

// Errors of the care team.
var (
	ErrInviteNotFound     = errors.New("no pending invite has this code")
	ErrSelfLink           = errors.New("a patient cannot follow themselves")
	ErrInviteLimitReached = errors.New("the patient already has 10 pending invites")
	// ErrInviteCodeTaken means another pending invite has the code: draw another.
	ErrInviteCodeTaken = errors.New("the invite code is taken")
)

// CareInvite is a row of care_invites.
type CareInvite struct {
	ID              uuid.UUID
	PatientID       uuid.UUID
	Type            string
	Code            string
	PermissionLevel *string
	Relationship    *string
	ExpiresAt       time.Time
	CreatedAt       time.Time
}

// NewCareInvite is what the patient asks for (UC055, UC056).
type NewCareInvite struct {
	Type            string
	PermissionLevel *string
	Relationship    *string
}

// Normalize trims the relationship and drops it when blank.
func (n *NewCareInvite) Normalize() {
	n.Relationship = trimmedOrNil(n.Relationship)
}

// Validate checks the invite: a caregiver invite needs a permission level, a
// clinician invite has neither level nor relationship.
func (n NewCareInvite) Validate() error {
	var v ValidationError
	switch n.Type {
	case InviteCaregiver:
		if n.PermissionLevel == nil {
			v.Add("permission_level", "is required for a caregiver invite")
		} else if !ValidPermission(*n.PermissionLevel) {
			v.Add("permission_level", "must be one of the listed values")
		}
		if n.Relationship != nil {
			checkText(&v, "relationship", *n.Relationship, maxRelationshipLength)
		}
	case InviteProfessional:
		if n.PermissionLevel != nil {
			v.Add("permission_level", "must be left out for a clinician invite")
		}
		if n.Relationship != nil {
			v.Add("relationship", "must be left out for a clinician invite")
		}
	default:
		v.Add("invite_type", "must be one of the listed values")
	}
	return v.OrNil()
}

// ValidPermission reports whether the level is one of caregiver_links.permission_level.
func ValidPermission(level string) bool {
	switch level {
	case AccessAlertsOnly, AccessAlertsAndValues, AccessFullAccess:
		return true
	}
	return false
}

// CheckRelationship validates a caregiver's relationship label.
func CheckRelationship(r *string) error {
	if r == nil {
		return nil
	}
	var v ValidationError
	checkText(&v, "relationship", *r, maxRelationshipLength)
	return v.OrNil()
}

// NewInviteCode draws a code from the alphabet with the random source
// (crypto/rand in the API).
func NewInviteCode(random io.Reader) (string, error) {
	b := make([]byte, InviteCodeLength)
	if _, err := io.ReadFull(random, b); err != nil {
		return "", fmt.Errorf("invite code: %w", err)
	}
	for i := range b {
		b[i] = InviteCodeAlphabet[int(b[i])%len(InviteCodeAlphabet)]
	}
	return string(b), nil
}

// The longest codes a person may type, spaces and dashes included (maxLength
// in the contract).
const (
	MaxInviteCodeInput  = 20
	MaxCompanyCodeInput = 30
)

// CheckCodeLength checks a code as typed. One that is too long is a mistake
// in the request, not a wrong code: it does not count towards the limit.
func CheckCodeLength(code string, maxLength int) error {
	if utf8.RuneCountInString(code) > maxLength {
		return Invalid("code", fmt.Sprintf("must be at most %d characters", maxLength))
	}
	return nil
}

// NormalizeCode is a code as typed by a person: upper case, without spaces
// or dashes.
func NormalizeCode(code string) string {
	var b strings.Builder
	for _, r := range strings.ToUpper(code) {
		if r == ' ' || r == '-' || r == '\t' {
			continue
		}
		b.WriteRune(r)
	}
	return b.String()
}

// ValidInviteCode reports whether a normalized code could be an invite code.
func ValidInviteCode(code string) bool {
	if len(code) != InviteCodeLength {
		return false
	}
	for _, r := range code {
		if !strings.ContainsRune(InviteCodeAlphabet, r) {
			return false
		}
	}
	return true
}

// AcceptedInvite is the result of accepting an invite (UC059, UC060).
type AcceptedInvite struct {
	Type            string
	PatientID       uuid.UUID
	PatientUserID   uuid.UUID
	PatientFullName string
	LinkID          *uuid.UUID // caregiver invites
	PermissionLevel *string
	AssignmentID    *uuid.UUID // clinician invites
}

// trimmedOrNil trims a text and returns nil when it is empty.
func trimmedOrNil(s *string) *string {
	if s == nil {
		return nil
	}
	t := strings.TrimSpace(*s)
	if t == "" {
		return nil
	}
	return &t
}

// --- The patient's care team (UC063–UC065, UC140) -----------------------------

// ReasonCaregiverLeft is the revocation reason when the caregiver leaves (UC065).
const ReasonCaregiverLeft = "Saída do cuidador"

const maxRevocationReasonLength = 255

// CaregiverLink is a row of caregiver_links, with the caregiver's name.
type CaregiverLink struct {
	ID               uuid.UUID
	PatientID        uuid.UUID
	UserID           uuid.UUID
	FullName         string
	Relationship     *string
	PermissionLevel  string
	Status           string
	LinkedAt         *time.Time
	RevokedAt        *time.Time
	RevocationReason *string
}

// ClinicianAssignment is a row of patient_professional_assignments, with the
// clinician's name and specialty.
type ClinicianAssignment struct {
	ID                 uuid.UUID
	PatientID          uuid.UUID
	ProfessionalID     uuid.UUID
	ProfessionalUserID uuid.UUID
	FullName           string
	Specialty          string
	SpecialtyLabel     string
	Institution        *string
	Status             string
	StartDate          time.Time
	EndDate            *time.Time
}

// CareTeam is everyone who follows the patient, or did.
type CareTeam struct {
	Caregivers []CaregiverLink
	Clinicians []ClinicianAssignment
}

// CaregiverChange is what the patient changes in a link (UC063). A nil
// level keeps it; SetRelationship with a nil Relationship clears it.
type CaregiverChange struct {
	PermissionLevel *string
	SetRelationship bool
	Relationship    *string
}

// Normalize trims the relationship and turns a blank one into a clear.
func (c *CaregiverChange) Normalize() {
	c.Relationship = trimmedOrNil(c.Relationship)
}

// Validate checks the change.
func (c CaregiverChange) Validate() error {
	var v ValidationError
	if c.PermissionLevel != nil && !ValidPermission(*c.PermissionLevel) {
		v.Add("permission_level", "must be one of the listed values")
	}
	if c.Relationship != nil {
		checkText(&v, "relationship", *c.Relationship, maxRelationshipLength)
	}
	return v.OrNil()
}

// RevocationReason trims the reason and checks its length.
func RevocationReason(reason *string) (*string, error) {
	r := trimmedOrNil(reason)
	if r == nil {
		return nil, nil
	}
	var v ValidationError
	checkText(&v, "reason", *r, maxRevocationReasonLength)
	return r, v.OrNil()
}

// EndedFollowUp says who was on each side of a follow-up that just ended.
type EndedFollowUp struct {
	PatientID          uuid.UUID
	PatientUserID      uuid.UUID
	ProfessionalUserID uuid.UUID
}
