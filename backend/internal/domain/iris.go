package domain

import (
	"time"

	"github.com/google/uuid"
)

// MaxIrisQuestionLength is the longest question Iris takes, in characters.
const MaxIrisQuestionLength = 500

// IrisMessage is a row of iris_chat_interactions: a question to Iris with its
// answer (DVT-84).
type IrisMessage struct {
	ID        uuid.UUID
	PatientID uuid.UUID
	Question  string // as the patient wrote it
	Answer    string // as the patient saw it
	// Snapshot is the JSON sent to the AI model: the question without
	// identifiers and the patient's numbers.
	Snapshot           []byte
	ModelVersion       string
	GuardrailTriggered bool // the model's answer broke a clinical rule and was replaced
	Rating             *string
	CreatedAt          time.Time
}
