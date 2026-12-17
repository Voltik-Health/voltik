package service

import (
	"context"
	"io"
	"log/slog"
	"slices"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

// careFake answers the care team calls the test makes; any other call panics
// on the nil CareStore.
type careFake struct {
	CareStore
	accepted     domain.AcceptedInvite
	link         domain.CaregiverLink
	levelChanged bool
	revoked      bool
	left         [2]uuid.UUID // the patient and the patient's user
	ended        domain.EndedFollowUp
}

func (f *careFake) FailedCodes(context.Context, uuid.UUID, string, time.Time) (int, time.Time, error) {
	return 0, time.Time{}, nil
}

func (f *careFake) AcceptCareInvite(context.Context, uuid.UUID, string, time.Time) (domain.AcceptedInvite, error) {
	return f.accepted, nil
}

func (f *careFake) UpdateCaregiver(context.Context, uuid.UUID, uuid.UUID, domain.CaregiverChange) (domain.CaregiverLink, bool, error) {
	return f.link, f.levelChanged, nil
}

func (f *careFake) RevokeCaregiver(context.Context, uuid.UUID, uuid.UUID, *string, uuid.UUID, domain.RequestMeta) (uuid.UUID, bool, error) {
	return f.link.UserID, f.revoked, nil
}

func (f *careFake) LeaveCaregiving(context.Context, uuid.UUID, uuid.UUID, domain.RequestMeta) (uuid.UUID, uuid.UUID, error) {
	return f.left[0], f.left[1], nil
}

func (f *careFake) EndAssignment(context.Context, domain.Account, uuid.UUID, bool, time.Time) (domain.EndedFollowUp, error) {
	return f.ended, nil
}

// pushLog records the pushes as "user event patient".
type pushLog []string

func (p *pushLog) Notify(_ context.Context, users []uuid.UUID, data map[string]string) {
	for _, u := range users {
		if data["type"] != PushCareTeamChanged {
			panic(data["type"])
		}
		*p = append(*p, u.String()+" "+data["event"]+" "+data["patient_id"])
	}
}

// expect checks the pushes sent since the last call.
func (p *pushLog) expect(t *testing.T, want ...string) {
	t.Helper()
	if !slices.Equal(*p, want) {
		t.Fatalf("pushes = %q, want %q", *p, want)
	}
	*p = nil
}

func TestCareTellsTheOtherSide(t *testing.T) {
	ctx := context.Background()
	pid, patientUser, caregiver, clinician := uuid.New(), uuid.New(), uuid.New(), uuid.New()
	patient := domain.Account{User: domain.User{ID: patientUser}, PatientID: &pid}
	push := func(user uuid.UUID, event string) string { return user.String() + " " + event + " " + pid.String() }

	store := &careFake{link: domain.CaregiverLink{UserID: caregiver}}
	pushes := &pushLog{}
	care := NewCare(store, nil, pushes, slog.New(slog.NewTextHandler(io.Discard, nil)))
	care.async = func(f func()) { f() }

	// Accepting an invite tells the patient who joined.
	store.accepted = domain.AcceptedInvite{Type: domain.InviteCaregiver, PatientID: pid, PatientUserID: patientUser}
	if _, err := care.AcceptInvite(ctx, domain.Account{User: domain.User{ID: caregiver}}, "abcd-2345"); err != nil {
		t.Fatal(err)
	}
	pushes.expect(t, push(patientUser, CareEventCaregiverJoined))
	store.accepted.Type = domain.InviteProfessional
	if _, err := care.AcceptInvite(ctx, domain.Account{User: domain.User{ID: clinician}}, "ABCD2345"); err != nil {
		t.Fatal(err)
	}
	pushes.expect(t, push(patientUser, CareEventClinicianJoined))

	// The caregiver hears of a new level, not of a new relationship.
	full := "full_access"
	store.levelChanged = true
	if _, err := care.UpdateCaregiver(ctx, patient, uuid.New(), domain.CaregiverChange{PermissionLevel: &full}); err != nil {
		t.Fatal(err)
	}
	pushes.expect(t, push(caregiver, CareEventPermissionChanged))
	store.levelChanged = false
	if _, err := care.UpdateCaregiver(ctx, patient, uuid.New(), domain.CaregiverChange{SetRelationship: true}); err != nil {
		t.Fatal(err)
	}
	pushes.expect(t)

	// A revocation is told once.
	store.revoked = true
	if err := care.RevokeCaregiver(ctx, patient, uuid.New(), nil, domain.RequestMeta{}); err != nil {
		t.Fatal(err)
	}
	pushes.expect(t, push(caregiver, CareEventCaregiverRevoked))
	store.revoked = false
	if err := care.RevokeCaregiver(ctx, patient, uuid.New(), nil, domain.RequestMeta{}); err != nil {
		t.Fatal(err)
	}
	pushes.expect(t)

	// The patient hears that the caregiver left.
	store.left = [2]uuid.UUID{pid, patientUser}
	if err := care.LeaveCaregiving(ctx, domain.Account{User: domain.User{ID: caregiver}}, uuid.New(), domain.RequestMeta{}); err != nil {
		t.Fatal(err)
	}
	pushes.expect(t, push(patientUser, CareEventCaregiverLeft))

	// The end of a follow-up is told to the other side, or to both when an admin ends it.
	store.ended = domain.EndedFollowUp{PatientID: pid, PatientUserID: patientUser, ProfessionalUserID: clinician}
	for _, c := range []struct {
		by   domain.Account
		want []string
	}{
		{patient, []string{push(clinician, CareEventFollowUpEnded)}},
		{domain.Account{User: domain.User{ID: clinician}}, []string{push(patientUser, CareEventFollowUpEnded)}},
		{domain.Account{User: domain.User{ID: uuid.New()}, Roles: []domain.Role{domain.RoleAdmin}},
			[]string{push(patientUser, CareEventFollowUpEnded), push(clinician, CareEventFollowUpEnded)}},
	} {
		if err := care.EndAssignment(ctx, c.by, uuid.New(), false); err != nil {
			t.Fatal(err)
		}
		pushes.expect(t, c.want...)
	}
}
