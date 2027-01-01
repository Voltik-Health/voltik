// Package telemedicine runs the messages and the video consultations between
// a patient and the clinicians who follow them (DVT-89, ADR 0013). The access
// rules and the audit log are in the queries (internal/repository): both
// happen in the transaction that reads.
package telemedicine

import (
	"context"
	"crypto/rand"
	"encoding/hex"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/service"
)

// Store is what the service needs from the database.
type Store interface {
	ListConversations(ctx context.Context, userID uuid.UUID, meta domain.RequestMeta) ([]domain.Conversation, error)
	ListMessages(ctx context.Context, userID, id uuid.UUID, after *uuid.UUID, meta domain.RequestMeta) (domain.MessagePage, error)
	SendMessage(ctx context.Context, userID, id uuid.UUID, body string, reportID *uuid.UUID) (domain.Message, uuid.UUID, error)
	MarkConversationRead(ctx context.Context, userID, id uuid.UUID) error

	FreeSlots(ctx context.Context, patientID, professionalID uuid.UUID, slots []time.Time) ([]time.Time, error)
	BookTeleconsultation(ctx context.Context, userID, patientID, professionalID uuid.UUID, at time.Time, roomToken string) (domain.Teleconsultation, error)
	ListTeleconsultations(ctx context.Context, userID uuid.UUID, from, to *time.Time, meta domain.RequestMeta) ([]domain.Teleconsultation, error)
	UpdateTeleconsultation(ctx context.Context, userID, id uuid.UUID, apply func(*domain.Teleconsultation) error, meta domain.RequestMeta) (domain.Teleconsultation, error)
}

type Service struct {
	store      Store
	notifier   service.Notifier
	background service.Background // sends the notifications
	videoURL   string             // the Jitsi server of the video rooms
	now        func() time.Time
}

func NewService(store Store, notifier service.Notifier, background service.Background, videoURL string) *Service {
	return &Service{store: store, notifier: notifier, background: background, videoURL: videoURL, now: time.Now}
}

// tell sends a push to the user, in the background. It only carries ids and the
// side the user is on: what a message says never goes through Firebase nor
// shows on a locked screen.
func (s *Service) tell(userID uuid.UUID, data map[string]string) {
	s.background.Go(data["type"], func() {
		s.notifier.Notify(context.Background(), []uuid.UUID{userID}, data)
	})
}

// --- Messages ----------------------------------------------------------------

func (s *Service) Conversations(ctx context.Context, a domain.Account, meta domain.RequestMeta) ([]domain.Conversation, error) {
	return s.store.ListConversations(ctx, a.ID, meta)
}

func (s *Service) Messages(ctx context.Context, a domain.Account, id uuid.UUID, after *uuid.UUID, meta domain.RequestMeta) (domain.MessagePage, error) {
	return s.store.ListMessages(ctx, a.ID, id, after, meta)
}

// Send adds a message to the conversation and tells the other side.
func (s *Service) Send(ctx context.Context, a domain.Account, id uuid.UUID, body string, reportID *uuid.UUID) (domain.Message, error) {
	body, err := domain.MessageBody(body)
	if err != nil {
		return domain.Message{}, err
	}
	m, other, err := s.store.SendMessage(ctx, a.ID, id, body, reportID)
	if err != nil {
		return domain.Message{}, err
	}
	s.tell(other, map[string]string{"type": "chat_message", "conversation_id": id.String(), "recipient_role": domain.OtherSide(m.SenderRole)})
	return m, nil
}

func (s *Service) MarkRead(ctx context.Context, a domain.Account, id uuid.UUID) error {
	return s.store.MarkConversationRead(ctx, a.ID, id)
}

// --- Teleconsultations --------------------------------------------------------

// Slots are the free slots of a clinician on a calendar day in Portugal.
func (s *Service) Slots(ctx context.Context, a domain.Account, professionalID uuid.UUID, day time.Time) ([]time.Time, error) {
	if a.PatientID == nil {
		return nil, domain.ErrPatientProfileNotFound
	}
	return s.store.FreeSlots(ctx, *a.PatientID, professionalID, domain.BookableSlots(day, s.now()))
}

// Book takes a slot for the patient and tells the clinician.
func (s *Service) Book(ctx context.Context, a domain.Account, professionalID uuid.UUID, at time.Time) (domain.Teleconsultation, error) {
	if a.PatientID == nil {
		return domain.Teleconsultation{}, domain.ErrPatientProfileNotFound
	}
	if err := domain.CheckSlot(at, s.now()); err != nil {
		return domain.Teleconsultation{}, err
	}
	token, err := newRoomToken()
	if err != nil {
		return domain.Teleconsultation{}, err
	}
	t, err := s.store.BookTeleconsultation(ctx, a.ID, *a.PatientID, professionalID, at, token)
	if err != nil {
		return domain.Teleconsultation{}, err
	}
	s.tellConsultation(t, "booked")
	return t, nil
}

func (s *Service) List(ctx context.Context, a domain.Account, from, to *time.Time, meta domain.RequestMeta) ([]domain.Teleconsultation, error) {
	if from != nil && to != nil && !to.After(*from) {
		return nil, domain.Invalid("to", "must be after from")
	}
	return s.store.ListTeleconsultations(ctx, a.ID, from, to, meta)
}

// Update changes the state or the notes, for the clinician of the consultation.
func (s *Service) Update(ctx context.Context, a domain.Account, id uuid.UUID, c domain.TeleconsultationChange, meta domain.RequestMeta) (domain.Teleconsultation, error) {
	return s.store.UpdateTeleconsultation(ctx, a.ID, id, func(t *domain.Teleconsultation) error {
		if t.FollowUp.Role != domain.SideProfessional {
			return domain.ErrNotFound
		}
		return t.Apply(c, s.now())
	}, meta)
}

// Cancel frees the slot, for either side, and tells the other.
func (s *Service) Cancel(ctx context.Context, a domain.Account, id uuid.UUID, meta domain.RequestMeta) error {
	t, err := s.store.UpdateTeleconsultation(ctx, a.ID, id, func(t *domain.Teleconsultation) error { return t.Cancel(s.now()) }, meta)
	if err != nil {
		return err
	}
	s.tellConsultation(t, "cancelled")
	return nil
}

func (s *Service) tellConsultation(t domain.Teleconsultation, event string) {
	s.tell(t.FollowUp.OtherUserID, map[string]string{"type": "teleconsultation_changed", "event": event, "teleconsultation_id": t.ID.String(),
		"recipient_role": domain.OtherSide(t.FollowUp.Role)})
}

// JoinURL is the video room of the consultation, or nil while it is closed.
func (s *Service) JoinURL(t domain.Teleconsultation) *string { return t.JoinURL(s.videoURL, s.now()) }

// newRoomToken is 128 random bits in 32 characters: whoever knows the token
// enters the video room.
func newRoomToken() (string, error) {
	b := make([]byte, 16)
	if _, err := rand.Read(b); err != nil {
		return "", err
	}
	return hex.EncodeToString(b), nil
}
