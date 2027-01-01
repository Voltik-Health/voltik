package domain

import (
	"fmt"
	"strings"
	"time"

	"github.com/google/uuid"
)

// Alert types, severities and states (alerts).
const (
	AlertCriticalLow        = "critical_low"
	AlertCriticalHigh       = "critical_high"
	AlertPredictedLow       = "predicted_low"
	AlertPredictedHigh      = "predicted_high"
	AlertSensorDisconnected = "sensor_disconnected"
	AlertSensorExpiring     = "sensor_expiring"

	SeverityInfo     = "info"
	SeverityWarning  = "warning"
	SeverityCritical = "critical"

	AlertPending      = "pending"
	AlertAcknowledged = "acknowledged"
	AlertResolved     = "resolved"
	AlertDismissed    = "dismissed"
)

// Notification channels and delivery states (alert_recipients).
const (
	ChannelPush  = "push"
	ChannelSMS   = "sms"
	ChannelEmail = "email"
	ChannelInApp = "in_app"

	DeliveryPending      = "pending"
	DeliverySent         = "sent"
	DeliveryDelivered    = "delivered"
	DeliveryRead         = "read"
	DeliveryAcknowledged = "acknowledged"
	DeliveryFailed       = "failed"
)

// Alert rules (SRS UC114, UC117, UC092).
const (
	// An alert of the same type raised in this window is not repeated: a
	// pending one gets the new value, and one already acknowledged or
	// resolved stays as it is. A dismissed one (a false alarm) does not count,
	// except for forecasts: a false forecast warning still waits its 30 minutes.
	AlertRepeatWindow = 30 * time.Minute
	// A reading older than this when its alert is raised is told in the past
	// tense ("Às 14:05 a glicemia esteve em ...").
	AlertPastTense = 10 * time.Minute
	// A critical alert still pending after this is escalated by SMS.
	EscalationDelay = 3 * time.Minute
	// A sensor without data for longer than this is disconnected.
	SensorSilence = 20 * time.Minute
	// A sensor expiring within this gets a warning.
	SensorExpiryNotice = 24 * time.Hour
)

// What a person may see of an alert: the patient and their clinician see
// everything, and a caregiver what the permission of their active link
// allows (caregiver_links.permission_level).
const (
	AccessPatient         = "patient"
	AccessAlertsOnly      = "alerts_only"
	AccessAlertsAndValues = "alerts_and_values"
	AccessFullAccess      = "full_access"
	AccessClinician       = "clinician"
)

// Alert is a row of alerts, with the patient found through its source.
type Alert struct {
	ID                  uuid.UUID
	PatientID           uuid.UUID
	Type                string
	Severity            string
	Title               string
	Message             string
	IrisSuggestedAction *string
	TriggeredAt         time.Time
	AckStatus           string
	AcknowledgedAt      *time.Time
	ResolutionNotes     *string
	SourceReadingID     *int64
	SourcePredictionID  *int64
	DeviceID            *uuid.UUID
	SourceValueMgDl     *int
	AcknowledgedBy      *Actor
	Recipients          []AlertRecipient
	CreatedAt           time.Time
}

// SeenWith is the alert as someone with this access sees it: a caregiver
// with alerts_only permission learns that something happened, not the
// glucose value, which whoever closed it may have written in the notes.
func (a Alert) SeenWith(access string) Alert {
	if access == AccessAlertsOnly {
		a.SourceValueMgDl = nil
		a.ResolutionNotes = nil
	}
	a.Message = AlertMessageFor(access, a.Type, a.Message)
	return a
}

// AlertMessageFor is the text of an alert for someone with this access. For
// a caregiver with alerts_only permission, glucose alerts get a text without
// the value, which still says when a late reading was; the other alerts have
// none. Only the patient can connect a Dexcom account again.
func AlertMessageFor(access, alertType, message string) string {
	if message == accountDisconnected && access != AccessPatient {
		return "A Dexcom deixou de dar os valores à Voltik. Só quem tem a conta pode voltar a ligá-la."
	}
	if access != AccessAlertsOnly {
		return message
	}
	if at, _, late := strings.Cut(message, " a glicemia esteve em "); late {
		switch alertType {
		case AlertCriticalLow:
			return at + " a glicemia esteve muito baixa."
		case AlertCriticalHigh:
			return at + " a glicemia esteve muito alta."
		}
	}
	switch alertType {
	case AlertCriticalLow:
		return "A glicemia está muito baixa."
	case AlertCriticalHigh:
		return "A glicemia está muito alta."
	case AlertPredictedLow:
		return "Prevê-se uma glicemia baixa nos próximos minutos."
	case AlertPredictedHigh:
		return "Prevê-se uma glicemia alta nos próximos minutos."
	}
	return message
}

// AlertChange is the result of acknowledging or closing an alert.
type AlertChange struct {
	Alert   Alert
	Changed bool   // the alert's state changed with this call
	Access  string // what the caller may see of it
}

// Closed reports whether the alert was resolved or dismissed.
func (a Alert) Closed() bool {
	return a.AckStatus == AlertResolved || a.AckStatus == AlertDismissed
}

// Actor is a person shown next to an action.
type Actor struct {
	UserID   uuid.UUID
	FullName string
}

// AlertRecipient is one person and one channel of an alert.
type AlertRecipient struct {
	ID             uuid.UUID
	AlertID        uuid.UUID
	UserID         uuid.UUID
	FullName       string
	Channel        string
	DeliveryStatus string
	SentAt         *time.Time
	DeliveredAt    *time.Time
	ReadAt         *time.Time
	AcknowledgedAt *time.Time
}

// AlertFilter narrows the alert history.
type AlertFilter struct {
	AckStatus *string
	Type      *string
	Severity  *string
	From      *time.Time
	To        *time.Time
	Limit     int
	Cursor    string
}

// NewAlert is an alert about to be raised.
type NewAlert struct {
	PatientID          uuid.UUID
	Type               string
	Severity           string
	Title              string
	Message            string
	SuggestedAction    *string
	TriggeredAt        time.Time
	SourceReadingID    *int64
	SourcePredictionID *int64
	DeviceID           *uuid.UUID
	// Escalate: critical alerts are escalated by SMS if nobody acknowledges them.
	Escalate bool
}

// BatchAlert is the one critical alert a batch of new readings may raise
// (UC114): about the newest critical reading of the batch that is less than
// AlertMaxAge old, and only when that reading is also the patient's latest
// (latest, nil when unknown). A newer reading inside the limits means the
// patient recovered, and a newer critical one already raised its alert. So a
// phone that sends an hour of readings at once raises at most one alert.
func BatchAlert(inserted []GlucoseReading, latest *GlucoseReading, t Thresholds, now time.Time) (NewAlert, bool) {
	var newest *GlucoseReading
	for i := range inserted {
		r := &inserted[i]
		if newest == nil || r.MeasuredAt.After(newest.MeasuredAt) {
			newest = r
		}
	}
	if newest == nil || now.Sub(newest.MeasuredAt) > AlertMaxAge {
		return NewAlert{}, false
	}
	if latest != nil && latest.MeasuredAt.After(newest.MeasuredAt) {
		return NewAlert{}, false
	}
	return CriticalAlertFor(*newest, t, now)
}

// CriticalAlertFor checks a reading against the patient's critical limits
// (at or below the low limit, at or above the high one). It returns false when
// the value is inside them.
func CriticalAlertFor(r GlucoseReading, t Thresholds, now time.Time) (NewAlert, bool) {
	var a NewAlert
	switch {
	case r.ValueMgDl <= t.CriticalLow:
		a.Type, a.Title = AlertCriticalLow, "Glicemia muito baixa"
		a.SuggestedAction = ptrTo("Siga o seu plano para hipoglicemia e volte a medir dentro de 15 minutos.")
	case r.ValueMgDl >= t.CriticalHigh:
		a.Type, a.Title = AlertCriticalHigh, "Glicemia muito alta"
		a.SuggestedAction = ptrTo("Siga o plano que combinou com a sua equipa de saúde para glicemias altas.")
	default:
		return a, false
	}
	id := r.ID
	a.PatientID = r.PatientID
	a.Severity = SeverityCritical
	a.Message = CriticalAlertMessage(r.ValueMgDl, r.Trend, r.MeasuredAt, now)
	a.TriggeredAt = r.MeasuredAt
	a.SourceReadingID = &id
	a.Escalate = true
	return a, true
}

// CriticalAlertMessage is the text of a critical alert, in Portuguese. A
// reading that arrived late is told in the past tense, with its time.
func CriticalAlertMessage(value int, trend string, at, now time.Time) string {
	if now.Sub(at) > AlertPastTense {
		return fmt.Sprintf("Às %s a glicemia esteve em %d mg/dL.", at.In(Lisbon).Format("15:04"), value)
	}
	suffix := map[string]string{
		TrendRisingFast:  " e a subir depressa",
		TrendRising:      " e a subir",
		TrendFalling:     " e a descer",
		TrendFallingFast: " e a descer depressa",
	}[trend]
	return fmt.Sprintf("A glicemia está em %d mg/dL%s.", value, suffix)
}

// SensorDisconnectedAlert is the warning for a sensor without data.
func SensorDisconnectedAlert(d Device, now time.Time) NewAlert {
	id := d.ID
	return NewAlert{
		PatientID:   d.PatientID,
		Type:        AlertSensorDisconnected,
		Severity:    SeverityWarning,
		Title:       "Sensor sem dados",
		Message:     "O sensor não envia leituras há mais de 20 minutos. Confirme que está perto do telemóvel e com o Bluetooth ligado.",
		TriggeredAt: now,
		DeviceID:    &id,
	}
}

const accountDisconnected = "A Dexcom deixou de dar os valores à Voltik. Abra Dispositivos e entre outra vez na sua conta."

// AccountDisconnectedAlert is the warning for a Dexcom account that stopped
// accepting Voltik (UC082 A2): only the patient can allow it again.
func AccountDisconnectedAlert(patientID, deviceID uuid.UUID, now time.Time) NewAlert {
	return NewAlert{
		PatientID:   patientID,
		Type:        AlertSensorDisconnected,
		Severity:    SeverityWarning,
		Title:       "Conta Dexcom desligada",
		Message:     accountDisconnected,
		TriggeredAt: now,
		DeviceID:    &deviceID,
	}
}

// SensorExpiringAlert is the notice for a sensor about to expire.
func SensorExpiringAlert(d Device, now time.Time) NewAlert {
	id := d.ID
	when := "em breve"
	if d.SensorExpiresAt != nil {
		exp := d.SensorExpiresAt.In(Lisbon)
		day := "amanhã"
		if LisbonDate(exp).Equal(LisbonDate(now)) {
			day = "hoje"
		}
		when = fmt.Sprintf("%s às %s", day, exp.Format("15:04"))
	}
	return NewAlert{
		PatientID:   d.PatientID,
		Type:        AlertSensorExpiring,
		Severity:    SeverityInfo,
		Title:       "Sensor a expirar",
		Message:     "O sensor expira " + when + ". Tenha um sensor novo à mão.",
		TriggeredAt: now,
		DeviceID:    &id,
	}
}

// PredictedLowAlert builds the warning raised when a forecast shows a risk of
// hypoglycaemia (DVT-81). The time in the text is when the forecast is for, not
// "in 30 minutes": the reading it starts from can be a few minutes old.
func PredictedLowAlert(p GlucosePrediction, now time.Time) NewAlert {
	id := p.ID
	return NewAlert{
		PatientID: p.PatientID,
		Type:      AlertPredictedLow,
		Severity:  SeverityWarning,
		Title:     "Risco de hipoglicemia",
		Message: fmt.Sprintf(
			"A previsão para as %s é de cerca de %d mg/dL (entre %d e %d mg/dL). A glicemia pode descer abaixo do intervalo alvo.",
			p.TargetTime().In(Lisbon).Format("15:04"), p.PredictedMgDl, p.CiLowMgDl, p.CiHighMgDl,
		),
		SuggestedAction:    ptrTo("Confirme a glicemia com uma picada no dedo e siga o plano para hipoglicemia combinado com o seu médico."),
		TriggeredAt:        now,
		SourcePredictionID: &id,
	}
}

func ptrTo[T any](v T) *T { return &v }
