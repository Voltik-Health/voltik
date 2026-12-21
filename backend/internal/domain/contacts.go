package domain

import (
	"errors"
	"fmt"
	"regexp"
	"strings"
	"time"
	"unicode"

	"github.com/google/uuid"
)

// Emergency contacts (UC050–UC054): people without a Voltik account who get
// a text when a critical alert is not acknowledged in time.

// MaxEmergencyContacts is how many emergency contacts a patient can have.
const MaxEmergencyContacts = 10

const (
	maxContactNameLength         = 150
	maxContactRelationshipLength = 50
	// A text names the patient up to twice; this keeps it short.
	maxSMSNameLength = 60
)

// Limits of the notice texts. The patient chooses the numbers, so without
// them an account could send texts at will to anyone, at Voltik's cost.
const (
	NoticeWindow        = 24 * time.Hour
	MaxNotices          = 5 // per patient
	MaxNoticesPerNumber = 1 // per patient and number
)

// NoticeAllowed says whether one more notice may be sent, given the patient's
// notices of the last NoticeWindow: how many in all, and how many to the same
// number. Beyond the limits the contact is saved and gets no notice.
func NoticeAllowed(sent, toNumber int) bool {
	return sent < MaxNotices && toNumber < MaxNoticesPerNumber
}

var (
	ErrContactLimitReached = errors.New("the patient already has 10 emergency contacts")
	ErrContactPhoneExists  = errors.New("the patient already has a contact with this number")
	ErrListOutdated        = errors.New("the list of contacts is not the list the server has")
)

// e164 is a phone number in international format, e.g. +351912345678.
var e164 = regexp.MustCompile(`^\+[1-9][0-9]{7,14}$`)

// NormalizePhone removes the spaces, dashes, dots and brackets people type
// in a phone number ("+351 912 345 678").
func NormalizePhone(phone string) string {
	return strings.Map(func(r rune) rune {
		if strings.ContainsRune(" \t-.()", r) {
			return -1
		}
		return r
	}, phone)
}

func checkPhone(v *ValidationError, phone string) {
	if !e164.MatchString(phone) {
		v.Add("phone", "must be in international format, e.g. +351912345678")
	}
}

// EmergencyContact is a row of emergency_contacts.
type EmergencyContact struct {
	ID           uuid.UUID
	PatientID    uuid.UUID
	FullName     string
	Relationship *string
	Phone        string
	CallPriority int // 1 gets the first text
	NotifyBySMS  bool
	CreatedAt    time.Time
	UpdatedAt    time.Time
}

// Normalize trims the texts and the phone.
func (c *EmergencyContact) Normalize() {
	c.FullName = strings.TrimSpace(c.FullName)
	c.Relationship = trimmedOrNil(c.Relationship)
	c.Phone = NormalizePhone(c.Phone)
}

// Validate checks the contact.
func (c EmergencyContact) Validate() error {
	var v ValidationError
	checkText(&v, "full_name", c.FullName, maxContactNameLength)
	if c.Relationship != nil {
		checkText(&v, "relationship", *c.Relationship, maxContactRelationshipLength)
	}
	checkPhone(&v, c.Phone)
	return v.OrNil()
}

// EmergencyContactChange is a PATCH of a contact: nil leaves a field as it is.
type EmergencyContactChange struct {
	FullName        *string
	SetRelationship bool
	Relationship    *string
	Phone           *string
	NotifyBySMS     *bool
}

// Apply changes the contact, normalizes it and checks it.
func (ch EmergencyContactChange) Apply(c *EmergencyContact) error {
	if ch.FullName != nil {
		c.FullName = *ch.FullName
	}
	if ch.SetRelationship {
		c.Relationship = ch.Relationship
	}
	if ch.Phone != nil {
		c.Phone = *ch.Phone
	}
	if ch.NotifyBySMS != nil {
		c.NotifyBySMS = *ch.NotifyBySMS
	}
	c.Normalize()
	return c.Validate()
}

// NeedsNotice says whether the contact must get the notice again after a
// change: a new number, or texts turned on.
func NeedsNotice(before, after EmergencyContact) bool {
	return after.NotifyBySMS && (!before.NotifyBySMS || before.Phone != after.Phone)
}

// CheckContactOrder checks the ids of a new order: at least one, at most 10,
// none repeated.
func CheckContactOrder(ids []uuid.UUID) error {
	if len(ids) == 0 || len(ids) > MaxEmergencyContacts {
		return Invalid("contact_ids", "must have between 1 and 10 contacts")
	}
	seen := map[uuid.UUID]bool{}
	for _, id := range ids {
		if seen[id] {
			return Invalid("contact_ids", "must not repeat a contact")
		}
		seen[id] = true
	}
	return nil
}

// ContactNoticeText is the text a new emergency contact gets, in Portuguese.
// It says who added them and how to stop, and nothing about the patient's
// health.
func ContactNoticeText(patientName string) string {
	return fmt.Sprintf("Voltik: %[1]s indicou este número como contacto de emergência. "+
		"Se %[1]s não confirmar um alerta grave, pode receber um SMS. "+
		"Para deixar de ser contacto, peça para retirarem o seu número.", smsName(patientName))
}

// smsName is a person's name as a text may carry it: letters, spaces,
// apostrophes, hyphens, and the dot of a title or an initial ("Dr. Ana
// Reis"). The person chooses the name, so it must not carry a link, a number
// or a control character.
func smsName(name string) string {
	var b strings.Builder
	runes := []rune(name)
	gap := false
	for i, r := range runes {
		switch {
		case unicode.IsLetter(r), unicode.IsMark(r), strings.ContainsRune("'’-", r) && b.Len() > 0:
			if gap && b.Len() > 0 {
				b.WriteByte(' ')
			}
			gap = false
			b.WriteRune(r)
		case r == '.' && i > 0 && unicode.IsLetter(runes[i-1]) && (i+1 == len(runes) || unicode.IsSpace(runes[i+1])):
			b.WriteRune(r)
		default:
			gap = true
		}
	}
	out := []rune(b.String())
	if len(out) > maxSMSNameLength {
		out = out[:maxSMSNameLength]
	}
	if len(out) == 0 {
		return "Alguém"
	}
	return strings.TrimSpace(string(out))
}
