package domain

import (
	"fmt"
	"time"

	"github.com/google/uuid"
)

// PushToken is a row of notification_tokens.
type PushToken struct {
	ID        uuid.UUID
	UserID    uuid.UUID
	Platform  string
	Token     string
	IsActive  bool
	CreatedAt time.Time
	UpdatedAt time.Time
}

// PushJob is an alert push waiting to be sent to one person.
type PushJob struct {
	RecipientID uuid.UUID
	AlertID     uuid.UUID
	UserID      uuid.UUID
	Attempts    int
	AlertType   string
	Severity    string
	Title       string
	Message     string
	AckStatus   string
	// ForecastAt is the time a forecast alert (predicted_low) warns about: its push
	// is useless after it.
	ForecastAt *time.Time
	// PatientID says who the alert is about, so a caregiver's app opens that
	// person. The patient's name goes in the push of caregivers.
	PatientID     uuid.UUID
	PatientUserID uuid.UUID
	PatientName   string
	// Access is what this person may see of the alert (AccessPatient or the
	// caregiver's permission). Empty when they no longer may: the link was
	// revoked, or an account was deleted, after the alert was raised.
	Access string
	Tokens []PushToken
}

// PushBody is the text of the notification for this person.
func (j PushJob) PushBody() string {
	message := AlertMessageFor(j.Access, j.AlertType, j.Message)
	if j.UserID == j.PatientUserID {
		return message
	}
	return j.PatientName + ": " + message
}

// SMSJob is a text waiting to be sent. Attempts counts this one.
type SMSJob struct {
	ID       uuid.UUID
	Phone    string
	Body     string
	Attempts int
	Notice   bool // a notice to a new emergency contact, not an escalation
	// Cancelled says why the text must not be sent any more (the alert was
	// closed, the caregiver's link revoked, the account deleted...); empty when
	// it must be sent.
	Cancelled string
}

// Escalation limits (UC117).
const (
	EscalationInterval = 3 * time.Minute
	// MaxEscalationSteps is the last step of an alert (the limit of
	// alerts.escalation_step): the caregivers, then one contact per step.
	MaxEscalationSteps = 20
	MaxSMSAttempts     = 3
	MaxPushAttempts    = 5
)

// EscalationText is the SMS of an escalation, in Portuguese. It has only the
// value, the time and the patient's name: never a diagnosis or a dose. With
// a nil value (caregivers with alerts_only permission) it has only the time.
func EscalationText(patientName, alertType string, value *int, at time.Time, toCaregiver bool) string {
	patientName = smsName(patientName)
	what := "a glicemia fora dos limites"
	switch alertType {
	case AlertCriticalLow:
		what = "a glicemia muito baixa"
	case AlertCriticalHigh:
		what = "a glicemia muito alta"
	}
	reading := fmt.Sprintf(" (às %s)", at.In(Lisbon).Format("15:04"))
	if value != nil {
		reading = fmt.Sprintf(" (%d mg/dL às %s)", *value, at.In(Lisbon).Format("15:04"))
	}
	if toCaregiver {
		return fmt.Sprintf("Voltik: %s tem %s%s e ainda ninguém confirmou o alerta. Abra a app Voltik para confirmar.",
			patientName, what, reading)
	}
	return fmt.Sprintf("Voltik: %s tem %s%s e ainda ninguém confirmou o alerta. Tente falar com %s.",
		patientName, what, reading, patientName)
}
