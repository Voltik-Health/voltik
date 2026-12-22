package handler

import (
	"context"

	"github.com/oapi-codegen/nullable"
	openapi_types "github.com/oapi-codegen/runtime/types"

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

// --- The patient's care team -------------------------------------------------

func toCaregiverLink(l domain.CaregiverLink) api.CaregiverLink {
	return api.CaregiverLink{
		Id:               l.ID,
		UserId:           l.UserID,
		FullName:         l.FullName,
		Relationship:     nullableOf(l.Relationship),
		PermissionLevel:  api.CarePermission(l.PermissionLevel),
		Status:           api.CaregiverLinkStatus(l.Status),
		LinkedAt:         nullableOf(utc(l.LinkedAt)),
		RevokedAt:        nullableOf(utc(l.RevokedAt)),
		RevocationReason: nullableOf(l.RevocationReason),
	}
}

func toClinicianAssignment(a domain.ClinicianAssignment) api.ClinicianAssignment {
	var end *openapi_types.Date
	if a.EndDate != nil {
		d := dateOf(*a.EndDate)
		end = &d
	}
	return api.ClinicianAssignment{
		Id:             a.ID,
		ProfessionalId: a.ProfessionalID,
		FullName:       a.FullName,
		Specialty:      a.Specialty,
		SpecialtyLabel: a.SpecialtyLabel,
		Institution:    nullableOf(a.Institution),
		Status:         api.AssignmentStatus(a.Status),
		StartDate:      dateOf(a.StartDate),
		EndDate:        nullableOf(end),
	}
}

func (s *Server) GetCareTeam(ctx context.Context, _ api.GetCareTeamRequestObject) (api.GetCareTeamResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	team, err := s.care.Team(ctx, a)
	if err != nil {
		return nil, err
	}
	out := api.CareTeam{
		Caregivers: make([]api.CaregiverLink, 0, len(team.Caregivers)),
		Clinicians: make([]api.ClinicianAssignment, 0, len(team.Clinicians)),
	}
	for _, l := range team.Caregivers {
		out.Caregivers = append(out.Caregivers, toCaregiverLink(l))
	}
	for _, c := range team.Clinicians {
		out.Clinicians = append(out.Clinicians, toClinicianAssignment(c))
	}
	return api.GetCareTeam200JSONResponse(out), nil
}

func (s *Server) UpdateCaregiver(ctx context.Context, req api.UpdateCaregiverRequestObject) (api.UpdateCaregiverResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	b := req.Body
	if b == nil {
		return nil, noBody()
	}
	if b.PermissionLevel == nil && !b.Relationship.IsSpecified() {
		return nil, &badRequest{message: "Send at least one field to change."}
	}
	var v domain.ValidationError
	checkEnum(&v, "permission_level", b.PermissionLevel)
	if err := v.OrNil(); err != nil {
		return nil, err
	}
	link, err := s.care.UpdateCaregiver(ctx, a, req.LinkId, domain.CaregiverChange{
		PermissionLevel: stringPtr(b.PermissionLevel),
		SetRelationship: b.Relationship.IsSpecified(),
		Relationship:    valueOf(b.Relationship),
	}, requestMeta(ctx))
	if err != nil {
		return nil, err
	}
	return api.UpdateCaregiver200JSONResponse(toCaregiverLink(link)), nil
}

func (s *Server) RevokeCaregiver(ctx context.Context, req api.RevokeCaregiverRequestObject) (api.RevokeCaregiverResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	var reason *string
	if req.Body != nil {
		reason = valueOf(req.Body.Reason)
	}
	if err := s.care.RevokeCaregiver(ctx, a, req.LinkId, reason, requestMeta(ctx)); err != nil {
		return nil, err
	}
	return api.RevokeCaregiver204Response{}, nil
}

func (s *Server) LeaveCaregiving(ctx context.Context, req api.LeaveCaregivingRequestObject) (api.LeaveCaregivingResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	if err := s.care.LeaveCaregiving(ctx, a, req.LinkId, requestMeta(ctx)); err != nil {
		return nil, err
	}
	return api.LeaveCaregiving204Response{}, nil
}

func (s *Server) EndAssignment(ctx context.Context, req api.EndAssignmentRequestObject) (api.EndAssignmentResponseObject, error) {
	a, err := account(ctx)
	if err != nil {
		return nil, err
	}
	transfer := req.Body != nil && req.Body.Transfer != nil && *req.Body.Transfer
	if err := s.care.EndAssignment(ctx, a, req.AssignmentId, transfer, requestMeta(ctx)); err != nil {
		return nil, err
	}
	return api.EndAssignment204Response{}, nil
}
