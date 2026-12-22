package handler

import (
	"context"

	"github.com/voltik/voltik/backend/internal/api"
	"github.com/voltik/voltik/backend/internal/domain"
)

// --- Emergency contacts (DVT-87) -------------------------------------------------

func toContact(c domain.EmergencyContact) api.EmergencyContact {
	return api.EmergencyContact{
		Id: c.ID, FullName: c.FullName, Relationship: nullableOf(c.Relationship), Phone: c.Phone,
		CallPriority: c.CallPriority, NotifyBySms: c.NotifyBySMS, CreatedAt: c.CreatedAt.UTC(), UpdatedAt: c.UpdatedAt.UTC(),
	}
}

func toContactList(contacts []domain.EmergencyContact) api.EmergencyContactList {
	out := api.EmergencyContactList{Items: make([]api.EmergencyContact, 0, len(contacts))}
	for _, c := range contacts {
		out.Items = append(out.Items, toContact(c))
	}
	return out
}

func (s *Server) ListEmergencyContacts(ctx context.Context, _ api.ListEmergencyContactsRequestObject) (api.ListEmergencyContactsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	contacts, err := s.care.ListContacts(ctx, a)
	if err != nil {
		return nil, err
	}
	return api.ListEmergencyContacts200JSONResponse(toContactList(contacts)), nil
}

func (s *Server) CreateEmergencyContact(ctx context.Context, req api.CreateEmergencyContactRequestObject) (api.CreateEmergencyContactResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	b := req.Body
	if b == nil {
		return nil, noBody()
	}
	notify := b.NotifyBySms == nil || *b.NotifyBySms
	c, err := s.care.CreateContact(ctx, a, domain.EmergencyContact{
		FullName: b.FullName, Relationship: valueOf(b.Relationship), Phone: b.Phone, NotifyBySMS: notify,
	})
	if err != nil {
		return nil, err
	}
	return api.CreateEmergencyContact201JSONResponse(toContact(c)), nil
}

func (s *Server) ReorderEmergencyContacts(ctx context.Context, req api.ReorderEmergencyContactsRequestObject) (api.ReorderEmergencyContactsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if req.Body == nil {
		return nil, noBody()
	}
	contacts, err := s.care.ReorderContacts(ctx, a, req.Body.ContactIds)
	if err != nil {
		return nil, err
	}
	return api.ReorderEmergencyContacts200JSONResponse(toContactList(contacts)), nil
}

func (s *Server) UpdateEmergencyContact(ctx context.Context, req api.UpdateEmergencyContactRequestObject) (api.UpdateEmergencyContactResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	b := req.Body
	if b == nil {
		return nil, noBody()
	}
	if b.FullName == nil && !b.Relationship.IsSpecified() && b.Phone == nil && b.NotifyBySms == nil {
		return nil, &badRequest{message: "Send at least one field to change."}
	}
	c, err := s.care.UpdateContact(ctx, a, req.ContactId, domain.EmergencyContactChange{
		FullName: b.FullName, SetRelationship: b.Relationship.IsSpecified(), Relationship: valueOf(b.Relationship),
		Phone: b.Phone, NotifyBySMS: b.NotifyBySms,
	})
	if err != nil {
		return nil, err
	}
	return api.UpdateEmergencyContact200JSONResponse(toContact(c)), nil
}

func (s *Server) DeleteEmergencyContact(ctx context.Context, req api.DeleteEmergencyContactRequestObject) (api.DeleteEmergencyContactResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if err := s.care.DeleteContact(ctx, a, req.ContactId); err != nil {
		return nil, err
	}
	return api.DeleteEmergencyContact204Response{}, nil
}

func (s *Server) ListPatientEmergencyContacts(ctx context.Context, req api.ListPatientEmergencyContactsRequestObject) (api.ListPatientEmergencyContactsResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	contacts, err := s.care.PatientContacts(ctx, a, req.PatientId, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	return api.ListPatientEmergencyContacts200JSONResponse(toContactList(contacts)), nil
}
