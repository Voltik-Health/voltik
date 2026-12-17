package handler

import (
	"context"

	"github.com/oapi-codegen/nullable"

	"github.com/voltik/voltik/backend/internal/api"
	"github.com/voltik/voltik/backend/internal/domain"
)

// The care team (DVT-87).

// valueOf is the value of an optional field: nil when it was left out or null.
func valueOf[T any](n nullable.Nullable[T]) *T {
	if !n.IsSpecified() || n.IsNull() {
		return nil
	}
	v := n.MustGet()
	return &v
}

// --- Invites -----------------------------------------------------------------

func toCareInvite(i domain.CareInvite) api.CareInvite {
	return api.CareInvite{
		Id:              i.ID,
		InviteType:      api.CareInviteType(i.Type),
		Code:            i.Code,
		PermissionLevel: nullableAs[api.CarePermission](i.PermissionLevel),
		Relationship:    nullableOf(i.Relationship),
		ExpiresAt:       i.ExpiresAt.UTC(),
		CreatedAt:       i.CreatedAt.UTC(),
	}
}

func (s *Server) ListCareInvites(ctx context.Context, _ api.ListCareInvitesRequestObject) (api.ListCareInvitesResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	invites, err := s.care.ListInvites(ctx, a)
	if err != nil {
		return nil, err
	}
	out := api.CareInviteList{Items: make([]api.CareInvite, 0, len(invites))}
	for _, i := range invites {
		out.Items = append(out.Items, toCareInvite(i))
	}
	return api.ListCareInvites200JSONResponse(out), nil
}

func (s *Server) CreateCareInvite(ctx context.Context, req api.CreateCareInviteRequestObject) (api.CreateCareInviteResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	b := req.Body
	if b == nil {
		return nil, noBody()
	}
	var v domain.ValidationError
	checkEnum(&v, "invite_type", &b.InviteType)
	checkEnum(&v, "permission_level", b.PermissionLevel)
	if err := v.OrNil(); err != nil {
		return nil, err
	}
	inv, err := s.care.CreateInvite(ctx, a, domain.NewCareInvite{
		Type:            string(b.InviteType),
		PermissionLevel: stringPtr(b.PermissionLevel),
		Relationship:    valueOf(b.Relationship),
	})
	if err != nil {
		return nil, err
	}
	return api.CreateCareInvite201JSONResponse(toCareInvite(inv)), nil
}

func (s *Server) CancelCareInvite(ctx context.Context, req api.CancelCareInviteRequestObject) (api.CancelCareInviteResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if err := s.care.CancelInvite(ctx, a, req.InviteId); err != nil {
		return nil, err
	}
	return api.CancelCareInvite204Response{}, nil
}

func (s *Server) AcceptCareInvite(ctx context.Context, req api.AcceptCareInviteRequestObject) (api.AcceptCareInviteResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	b := req.Body
	if b == nil {
		return nil, noBody()
	}
	acc, err := s.care.AcceptInvite(ctx, a, b.Code)
	if err != nil {
		return nil, err
	}
	return api.AcceptCareInvite200JSONResponse{
		InviteType:      api.CareInviteType(acc.Type),
		PatientId:       acc.PatientID,
		PatientFullName: acc.PatientFullName,
		LinkId:          nullableOf(acc.LinkID),
		PermissionLevel: nullableAs[api.CarePermission](acc.PermissionLevel),
		AssignmentId:    nullableOf(acc.AssignmentID),
	}, nil
}
