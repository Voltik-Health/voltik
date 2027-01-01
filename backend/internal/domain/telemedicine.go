package domain

import (
	"errors"
	"slices"
	"strings"
	"time"

	"github.com/google/uuid"
)

// Messages and teleconsultations between a patient and the clinicians who
// follow them (DVT-89, ADR 0013).

// The side of a follow-up (chat_messages.sender_role).
const (
	SidePatient      = "patient"
	SideProfessional = "professional"
)

// OtherSide is who receives what the side does.
func OtherSide(side string) string {
	if side == SidePatient {
		return SideProfessional
	}
	return SidePatient
}

// --- Messages ----------------------------------------------------------------

const (
	AttachmentNone   = "none"
	AttachmentReport = "clinical_report_pdf"

	MessagePageSize  = 200
	maxMessageLength = 2000

	// Each message is a push to the other side.
	MaxMessagesPerMinute = 20 // from one side of a conversation
)

// AttachedReport is what a message shows of the report sent with it.
type AttachedReport struct {
	ID        uuid.UUID
	StartDate time.Time
	EndDate   time.Time
}

// Message is a row of chat_messages. Report is nil without an attachment, or
// when the patient deleted the report.
type Message struct {
	ID             uuid.UUID
	SenderRole     string
	Body           string
	AttachmentType string
	Report         *AttachedReport
	SentAt         time.Time
	ReadAt         *time.Time
}

// MessagePage is a part of a conversation. The other side has read what the
// caller sent up to ReadUpTo.
type MessagePage struct {
	Items    []Message
	HasMore  bool
	ReadUpTo *time.Time
}

// FollowUp is a follow-up as one of its two sides sees it.
type FollowUp struct {
	ID               uuid.UUID // the assignment, and the id of its conversation in the API
	Role             string    // SidePatient or SideProfessional
	Active           bool
	PatientID        uuid.UUID
	PatientName      string
	ProfessionalID   uuid.UUID
	ProfessionalName string
	SpecialtyLabel   string
	OtherUserID      uuid.UUID // who gets the pushes about what the caller does
}

// Conversation is an item of the list of conversations.
type Conversation struct {
	FollowUp
	Unread      int
	LastMessage *Message
}

// MessageBody trims the text of a message and checks its length.
func MessageBody(body string) (string, error) {
	var v ValidationError
	checkText(&v, "body", strings.TrimSpace(body), maxMessageLength)
	return strings.TrimSpace(body), v.OrNil()
}

// --- Teleconsultations --------------------------------------------------------

// States of a teleconsultation.
const (
	ConsultationScheduled  = "scheduled"
	ConsultationInProgress = "in_progress"
	ConsultationCompleted  = "completed"
	ConsultationCancelled  = "cancelled"
	ConsultationNoShow     = "no_show"
)

const (
	ConsultationMinutes = 30
	RoomOpensBefore     = 10 * time.Minute
	RoomClosesAfter     = time.Hour // counted from the start

	// Every clinician works Monday to Friday, 09:00-17:00 in Portugal.
	// shortcut: no holidays and no personal schedules, use professional_availability when clinicians need their own.
	firstSlotHour, lastSlotHour = 9, 17

	// One patient cannot fill the agenda of a clinician.
	BookingDays              = 28 // how far ahead a slot can be, counted in days in Portugal
	MaxUpcomingConsultations = 3  // of a patient, with all their clinicians
)

var (
	// ErrSlotTaken: the clinician or the patient has a consultation at that time.
	ErrSlotTaken = errors.New("the slot is no longer free")
	// ErrConsultationLimitReached: the patient has MaxUpcomingConsultations still to come.
	ErrConsultationLimitReached = errors.New("the patient has too many consultations booked")
)

// ConsultationSlots are the starts of the slots of a calendar day in Portugal.
func ConsultationSlots(day time.Time) []time.Time {
	y, m, d := day.Date()
	if wd := day.Weekday(); wd == time.Saturday || wd == time.Sunday {
		return nil
	}
	var slots []time.Time
	for minute := firstSlotHour * 60; minute < lastSlotHour*60; minute += ConsultationMinutes {
		slots = append(slots, time.Date(y, m, d, 0, minute, 0, 0, Lisbon))
	}
	return slots
}

// BookableSlots are the slots of a day that have not started, in the next
// BookingDays.
func BookableSlots(day, now time.Time) []time.Time {
	slots := []time.Time{}
	for _, slot := range ConsultationSlots(day) {
		if slot.After(now) && !tooFarAhead(slot, now) {
			slots = append(slots, slot)
		}
	}
	return slots
}

func tooFarAhead(at, now time.Time) bool {
	return LisbonDate(at).After(LisbonDate(now).AddDate(0, 0, BookingDays))
}

// CheckSlot checks that a consultation can be booked at that time.
func CheckSlot(at, now time.Time) error {
	if !at.After(now) {
		return Invalid("scheduled_at", "must be in the future")
	}
	if tooFarAhead(at, now) {
		return Invalid("scheduled_at", "must be in the next 4 weeks")
	}
	if !slices.ContainsFunc(ConsultationSlots(at.In(Lisbon)), at.Equal) {
		return Invalid("scheduled_at", "is not the start of a slot")
	}
	return nil
}

// Teleconsultation is a row of teleconsultations, as one of its two sides sees it.
type Teleconsultation struct {
	ID              uuid.UUID
	FollowUp        FollowUp
	ScheduledAt     time.Time
	DurationMinutes int
	Type            string
	Status          string
	RoomToken       *string
	ClinicalNotes   *string
}

func (t Teleconsultation) RoomOpensAt() time.Time  { return t.ScheduledAt.Add(-RoomOpensBefore) }
func (t Teleconsultation) RoomClosesAt() time.Time { return t.ScheduledAt.Add(RoomClosesAfter) }

// JoinURL is the video room on the server at baseURL, or nil while it is
// closed: the link is the only key of the room, so it never leaves the API
// early. It closes for both sides when the follow-up ends.
func (t Teleconsultation) JoinURL(baseURL string, now time.Time) *string {
	live := t.FollowUp.Active && (t.Status == ConsultationScheduled || t.Status == ConsultationInProgress)
	if t.RoomToken == nil || !live || now.Before(t.RoomOpensAt()) || !now.Before(t.RoomClosesAt()) {
		return nil
	}
	url := baseURL + "/voltik-" + *t.RoomToken
	return &url
}

// Cancel frees the slot of a consultation that has not started.
func (t *Teleconsultation) Cancel(now time.Time) error {
	if t.Status != ConsultationScheduled || !now.Before(t.ScheduledAt) {
		return InvalidState("Only a scheduled consultation that has not started can be cancelled.")
	}
	t.Status = ConsultationCancelled
	return nil
}

// TeleconsultationChange is what the clinician changes. A nil Status keeps
// it; SetNotes with nil Notes clears them.
type TeleconsultationChange struct {
	Status   *string
	SetNotes bool
	Notes    *string
}

// Apply makes the change, when the state of the consultation allows it.
func (t *Teleconsultation) Apply(c TeleconsultationChange, now time.Time) error {
	if t.Status == ConsultationCancelled {
		return InvalidState("A cancelled consultation cannot be changed.")
	}
	if c.SetNotes {
		notes, err := ClinicalNotes(c.Notes)
		if err != nil {
			return err
		}
		t.ClinicalNotes = notes
	}
	if c.Status == nil || *c.Status == t.Status {
		return nil
	}
	switch {
	case t.Status == ConsultationCompleted || t.Status == ConsultationNoShow:
		return InvalidState("This consultation has already ended.")
	case *c.Status != ConsultationInProgress && *c.Status != ConsultationCompleted && *c.Status != ConsultationNoShow:
		return Invalid("status", "must be one of the listed values")
	case now.Before(t.RoomOpensAt()), *c.Status == ConsultationNoShow && now.Before(t.ScheduledAt):
		return InvalidState("It is too early for this change.")
	}
	t.Status = *c.Status
	return nil
}
