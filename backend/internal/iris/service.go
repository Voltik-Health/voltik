// Package iris is the Iris assistant (DVT-84): it answers the patient's
// questions and writes the tip of the day with an external AI model.
//
// The model never learns who the patient is: context.go picks what it gets and
// redact.go cleans the question. safety.go has the
// clinical rules, and package guardrail checks them.
package iris

import (
	"context"
	"encoding/json"
	"errors"
	"fmt"
	"log/slog"
	"strings"
	"time"
	"unicode/utf8"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/guardrail"
	"github.com/voltik/voltik/backend/internal/service"
)

const (
	// MaxQuestionsPerHour limits what each user can ask: every question calls
	// the AI model.
	MaxQuestionsPerHour = 20
	// The apps wait 20 seconds for an answer.
	answerTimeout = 18 * time.Second
)

// Store is what Iris needs from the database.
type Store interface {
	HasActiveConsent(ctx context.Context, userID uuid.UUID, docType string) (bool, error)
	PatientCard(ctx context.Context, patientID uuid.UUID) (domain.PatientCard, error)
	KnownNames(ctx context.Context, patientID uuid.UUID) ([]string, error)

	ReadingPoints(ctx context.Context, patientID uuid.UUID, from, to time.Time) ([]domain.Point, error)
	LatestReading(ctx context.Context, patientID uuid.UUID) (domain.GlucoseReading, error)
	LatestPrediction(ctx context.Context, patientID uuid.UUID, since time.Time) (domain.GlucosePrediction, error)
	ListMeals(ctx context.Context, patientID uuid.UUID, from, to time.Time) ([]domain.Meal, error)
	ListInsulinLogs(ctx context.Context, patientID uuid.UUID, from, to time.Time) ([]domain.InsulinLog, []domain.InsulinDailyTotal, error)
	ListActivities(ctx context.Context, patientID uuid.UUID, from, to time.Time) ([]domain.Activity, error)
	ActiveMinutes(ctx context.Context, patientID uuid.UUID, from, to time.Time) (int, error)
	NextPatientConsultation(ctx context.Context, patientID uuid.UUID, now time.Time) (*time.Time, error)

	SaveIrisMessage(ctx context.Context, m domain.IrisMessage) (domain.IrisMessage, error)
	RateIrisMessage(ctx context.Context, patientID, id uuid.UUID, rating string) error
	ClaimIrisInsight(ctx context.Context, patientID uuid.UUID, day, now time.Time) (insight *string, claimed bool, err error)
	SaveIrisInsight(ctx context.Context, patientID uuid.UUID, day time.Time, insight string) error
}

// Service answers for Iris.
type Service struct {
	store   Store
	ai      service.AI
	limiter *service.HourlyLimiter
	log     *slog.Logger
	now     func() time.Time
}

func NewService(store Store, ai service.AI, log *slog.Logger) *Service {
	return &Service{store: store, ai: ai, limiter: service.NewHourlyLimiter(MaxQuestionsPerHour), log: log, now: time.Now}
}

// patient returns the caller's patient profile once they accepted the
// external_ai_processing consent (RGPD): without it Iris does nothing.
func (s *Service) patient(ctx context.Context, a domain.Account) (uuid.UUID, error) {
	if a.PatientID == nil {
		return uuid.Nil, domain.ErrPatientProfileNotFound
	}
	ok, err := s.store.HasActiveConsent(ctx, a.ID, domain.DocExternalAIProcessing)
	if err == nil && !ok {
		err = domain.ErrConsentRequired
	}
	return *a.PatientID, err
}

// payload is exactly what goes to the AI model after the fixed prompt, and
// what clinical_context_snapshot keeps.
type payload struct {
	Question string `json:"question,omitempty"`
	Data     Data   `json:"data"`
}

// generate asks the model and returns its text and version.
func (s *Service) generate(ctx context.Context, prompt string, snapshot []byte) (string, string, error) {
	ctx, cancel := context.WithTimeout(ctx, answerTimeout)
	defer cancel()
	var out struct {
		Text string `json:"text"`
	}
	model, err := s.ai.GenerateJSON(ctx, systemPrompt+prompt+string(snapshot), nil, answerSchema, &out)
	text := strings.TrimSpace(strings.ReplaceAll(out.Text, "\x00", ""))
	if err == nil && text == "" {
		err = errors.New("empty answer")
	}
	return text, model, err
}

// Ask answers a question and saves it. language is the one of the app.
func (s *Service) Ask(ctx context.Context, a domain.Account, question, language string) (domain.IrisMessage, error) {
	question = strings.TrimSpace(question)
	if n := utf8.RuneCountInString(question); n < 1 || n > domain.MaxIrisQuestionLength {
		return domain.IrisMessage{}, domain.Invalid("question", fmt.Sprintf("must have between 1 and %d characters", domain.MaxIrisQuestionLength))
	}
	pid, err := s.patient(ctx, a)
	if err != nil {
		return domain.IrisMessage{}, err
	}
	if !s.ai.Configured() {
		return domain.IrisMessage{}, domain.ErrServiceUnavailable
	}
	now := s.now()
	if ok, wait := s.limiter.Allow(a.ID, now); !ok {
		return domain.IrisMessage{}, domain.RateLimited(fmt.Sprintf("At most %d questions can be asked in an hour.", MaxQuestionsPerHour), wait)
	}
	card, err := s.store.PatientCard(ctx, pid)
	if err != nil {
		return domain.IrisMessage{}, err
	}
	names, err := s.store.KnownNames(ctx, pid)
	if err != nil {
		return domain.IrisMessage{}, err
	}
	data, err := s.buildData(ctx, pid, card.Thresholds, now)
	if err != nil {
		return domain.IrisMessage{}, err
	}
	snapshot, err := json.Marshal(payload{Question: redact(question, append(names, card.FullName), card.BirthDate), Data: data})
	if err != nil {
		return domain.IrisMessage{}, err
	}
	answer, model, failure := s.generate(ctx, fmt.Sprintf(askPrompt, languages[language]), snapshot)
	m := domain.IrisMessage{PatientID: pid, Question: question, Answer: answer, Snapshot: snapshot, ModelVersion: model}
	if failure != nil {
		s.log.Warn("Iris did not answer", "error", failure)
		m.ModelVersion = "none"
	} else if guardrail.Breaks(answer) {
		s.log.Warn("Iris: an answer broke the clinical rules and was replaced", "model", model)
		m.Answer, m.GuardrailTriggered = refusals[language], true
	}
	latest, err := s.store.LatestReading(ctx, pid)
	if err != nil && !errors.Is(err, domain.ErrNotFound) {
		return domain.IrisMessage{}, err
	}
	if now = s.now(); err == nil && isLow(latest, card.Thresholds, now) {
		m.Answer = strings.TrimSpace(lowWarning(language, latest.ValueMgDl, max(0, now.Sub(latest.MeasuredAt))) + m.Answer)
	} else if failure != nil { // a low value gets its warning even without the model
		return domain.IrisMessage{}, domain.ErrServiceUnavailable
	}
	return s.store.SaveIrisMessage(ctx, m)
}

// Rate saves what the patient thought of an answer.
func (s *Service) Rate(ctx context.Context, a domain.Account, id uuid.UUID, rating string) error {
	pid, err := s.patient(ctx, a)
	if err != nil {
		return err
	}
	return s.store.RateIrisMessage(ctx, pid, id, rating)
}

// Insight returns the tip of the day, written on the first request of the day,
// or domain.ErrNotFound when there is none.
func (s *Service) Insight(ctx context.Context, a domain.Account, language string) (time.Time, string, error) {
	now := s.now()
	today := domain.LisbonDate(now)
	pid, err := s.patient(ctx, a)
	if err != nil {
		return today, "", err
	}
	if !s.ai.Configured() {
		return today, "", domain.ErrNotFound
	}
	tip, claimed, err := s.store.ClaimIrisInsight(ctx, pid, today, now)
	if err != nil {
		return today, "", err
	}
	if tip != nil {
		return today, *tip, nil
	}
	if !claimed {
		return today, "", domain.ErrNotFound
	}
	// The tip is made once a day: finish it even if the patient leaves the screen.
	ctx = context.WithoutCancel(ctx)
	card, err := s.store.PatientCard(ctx, pid)
	if err != nil {
		return today, "", err
	}
	data, _, err := s.weekData(ctx, pid, card.Thresholds, now)
	if err != nil {
		return today, "", err
	}
	if data.Last7Days == nil {
		return today, "", domain.ErrNotFound
	}
	snapshot, err := json.Marshal(payload{Data: data})
	if err != nil {
		return today, "", err
	}
	text, _, err := s.generate(ctx, fmt.Sprintf(insightPrompt, languages[language]), snapshot)
	if err == nil && guardrail.Breaks(text) {
		err = errors.New("the tip broke the clinical rules")
	}
	if err != nil {
		s.log.Warn("Iris: no tip of the day", "error", err)
		return today, "", domain.ErrNotFound
	}
	return today, text, s.store.SaveIrisInsight(ctx, pid, today, text)
}
