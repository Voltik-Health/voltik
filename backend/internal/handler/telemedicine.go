package handler

import (
	"context"
	"time"

	"github.com/oapi-codegen/nullable"

	"github.com/voltik/voltik/backend/internal/api"
	"github.com/voltik/voltik/backend/internal/domain"
)

// Messages and teleconsultations (DVT-89).

// --- Messages ----------------------------------------------------------------

func toMessage(m domain.Message) api.Message {
	report := nullable.NewNullNullable[api.AttachedReport]()
	if m.Report != nil {
		report.Set(api.AttachedReport{Id: m.Report.ID, StartDate: dateOf(m.Report.StartDate), EndDate: dateOf(m.Report.EndDate)})
	}
	return api.Message{
		Id:             m.ID,
		SenderRole:     api.ParticipantRole(m.SenderRole),
		Body:           m.Body,
		AttachmentType: api.MessageAttachmentType(m.AttachmentType),
		AttachedReport: report,
		SentAt:         m.SentAt.UTC(),
		ReadAt:         nullableOf(utc(m.ReadAt)),
	}
}

func (s *Server) ListConversations(ctx context.Context, _ api.ListConversationsRequestObject) (api.ListConversationsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	conversations, err := s.telemedicine.Conversations(ctx, a, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	out := api.ConversationList{Items: make([]api.Conversation, 0, len(conversations))}
	for _, c := range conversations {
		last := nullable.NewNullNullable[api.Message]()
		if c.LastMessage != nil {
			last.Set(toMessage(*c.LastMessage))
		}
		out.Items = append(out.Items, api.Conversation{
			Id:                         c.ID,
			MyRole:                     api.ParticipantRole(c.Role),
			PatientId:                  c.PatientID,
			PatientFullName:            c.PatientName,
			ProfessionalId:             c.ProfessionalID,
			ProfessionalFullName:       c.ProfessionalName,
			ProfessionalSpecialtyLabel: c.SpecialtyLabel,
			Active:                     c.Active,
			UnreadCount:                c.Unread,
			LastMessage:                last,
		})
	}
	return api.ListConversations200JSONResponse(out), nil
}

func (s *Server) ListMessages(ctx context.Context, req api.ListMessagesRequestObject) (api.ListMessagesResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	page, err := s.telemedicine.Messages(ctx, a, req.ConversationId, req.Params.After, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	out := api.MessagePage{Items: make([]api.Message, 0, len(page.Items)), HasMore: page.HasMore, ReadUpTo: nullableOf(utc(page.ReadUpTo))}
	for _, m := range page.Items {
		out.Items = append(out.Items, toMessage(m))
	}
	return api.ListMessages200JSONResponse(out), nil
}

func (s *Server) SendMessage(ctx context.Context, req api.SendMessageRequestObject) (api.SendMessageResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if req.Body == nil {
		return nil, noBody()
	}
	m, err := s.telemedicine.Send(ctx, a, req.ConversationId, req.Body.Body, valueOf(req.Body.AttachedReportId))
	if err != nil {
		return nil, err
	}
	return api.SendMessage201JSONResponse(toMessage(m)), nil
}

func (s *Server) MarkConversationRead(ctx context.Context, req api.MarkConversationReadRequestObject) (api.MarkConversationReadResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if err := s.telemedicine.MarkRead(ctx, a, req.ConversationId); err != nil {
		return nil, err
	}
	return api.MarkConversationRead204Response{}, nil
}

// --- Teleconsultations --------------------------------------------------------

func (s *Server) toTeleconsultation(t domain.Teleconsultation) api.Teleconsultation {
	return api.Teleconsultation{
		Id:                         t.ID,
		AssignmentId:               t.FollowUp.ID,
		MyRole:                     api.ParticipantRole(t.FollowUp.Role),
		PatientId:                  t.FollowUp.PatientID,
		PatientFullName:            t.FollowUp.PatientName,
		ProfessionalId:             t.FollowUp.ProfessionalID,
		ProfessionalFullName:       t.FollowUp.ProfessionalName,
		ProfessionalSpecialtyLabel: t.FollowUp.SpecialtyLabel,
		ScheduledAt:                t.ScheduledAt.UTC(),
		DurationMinutes:            t.DurationMinutes,
		ConsultationType:           api.TeleconsultationConsultationType(t.Type),
		Status:                     api.TeleconsultationStatus(t.Status),
		JoinOpensAt:                t.RoomOpensAt().UTC(),
		JoinClosesAt:               t.RoomClosesAt().UTC(),
		JoinUrl:                    nullableOf(s.telemedicine.JoinURL(t)),
		ClinicalNotes:              nullableOf(t.ClinicalNotes),
	}
}

func (s *Server) ListTeleconsultationSlots(ctx context.Context, req api.ListTeleconsultationSlotsRequestObject) (api.ListTeleconsultationSlotsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	slots, err := s.telemedicine.Slots(ctx, a, req.Params.ProfessionalId, req.Params.Date.Time)
	if err != nil {
		return nil, err
	}
	out := api.TeleconsultationSlotList{Items: make([]time.Time, 0, len(slots)), DurationMinutes: domain.ConsultationMinutes}
	for _, slot := range slots {
		out.Items = append(out.Items, slot.UTC())
	}
	return api.ListTeleconsultationSlots200JSONResponse(out), nil
}

func (s *Server) ListTeleconsultations(ctx context.Context, req api.ListTeleconsultationsRequestObject) (api.ListTeleconsultationsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	list, err := s.telemedicine.List(ctx, a, req.Params.From, req.Params.To, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	out := api.TeleconsultationList{Items: make([]api.Teleconsultation, 0, len(list))}
	for _, t := range list {
		out.Items = append(out.Items, s.toTeleconsultation(t))
	}
	return api.ListTeleconsultations200JSONResponse(out), nil
}

func (s *Server) BookTeleconsultation(ctx context.Context, req api.BookTeleconsultationRequestObject) (api.BookTeleconsultationResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if req.Body == nil {
		return nil, noBody()
	}
	t, err := s.telemedicine.Book(ctx, a, req.Body.ProfessionalId, req.Body.ScheduledAt)
	if err != nil {
		return nil, err
	}
	return api.BookTeleconsultation201JSONResponse(s.toTeleconsultation(t)), nil
}

func (s *Server) UpdateTeleconsultation(ctx context.Context, req api.UpdateTeleconsultationRequestObject) (api.UpdateTeleconsultationResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	b := req.Body
	if b == nil {
		return nil, noBody()
	}
	if b.Status == nil && !b.ClinicalNotes.IsSpecified() {
		return nil, &badRequest{message: "Send at least one field to change."}
	}
	t, err := s.telemedicine.Update(ctx, a, req.TeleconsultationId, domain.TeleconsultationChange{
		Status:   stringPtr(b.Status),
		SetNotes: b.ClinicalNotes.IsSpecified(),
		Notes:    valueOf(b.ClinicalNotes),
	}, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	return api.UpdateTeleconsultation200JSONResponse(s.toTeleconsultation(t)), nil
}

func (s *Server) CancelTeleconsultation(ctx context.Context, req api.CancelTeleconsultationRequestObject) (api.CancelTeleconsultationResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if err := s.telemedicine.Cancel(ctx, a, req.TeleconsultationId, requestMeta(ctx)); err != nil {
		return nil, err
	}
	return api.CancelTeleconsultation204Response{}, nil
}
