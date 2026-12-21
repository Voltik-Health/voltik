package service

import (
	"context"
	"errors"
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
	attempts     int    // codes that count towards the limit
	acceptErr    error  // the answer of AcceptCareInvite
	onAccept     func() // runs while the code is tried
}

func (f *careFake) ReserveCodeAttempt(context.Context, uuid.UUID, string, time.Time) (int64, error) {
	f.attempts++
	return 1, nil
}

func (f *careFake) ForgetCodeAttempt(ctx context.Context, _ int64) error {
	if ctx.Err() == nil {
		f.attempts--
	}
	return ctx.Err()
}

func (f *careFake) AcceptCareInvite(context.Context, uuid.UUID, string, time.Time) (domain.AcceptedInvite, error) {
	if f.attempts == 0 {
		panic("the code is tried before the attempt is saved")
	}
	if f.onAccept != nil {
		f.onAccept()
	}
	return f.accepted, f.acceptErr
}

func (f *careFake) UpdateCaregiver(context.Context, uuid.UUID, uuid.UUID, domain.CaregiverChange, uuid.UUID, domain.RequestMeta) (domain.CaregiverLink, bool, error) {
	return f.link, f.levelChanged, nil
}

func (f *careFake) RevokeCaregiver(context.Context, uuid.UUID, uuid.UUID, *string, uuid.UUID, domain.RequestMeta) (uuid.UUID, bool, error) {
	return f.link.UserID, f.revoked, nil
}

func (f *careFake) LeaveCaregiving(context.Context, uuid.UUID, uuid.UUID, domain.RequestMeta) (uuid.UUID, uuid.UUID, error) {
	return f.left[0], f.left[1], nil
}

func (f *careFake) EndAssignment(context.Context, domain.Account, uuid.UUID, bool, time.Time, domain.RequestMeta) (domain.EndedFollowUp, error) {
	return f.ended, nil
}

// inline runs the background tasks before the call returns.
type inline struct{}

func (inline) Go(_ string, task func()) { task() }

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

// An attempt is saved before the code is tried, and only a right code takes it
// back: also when the caller leaves in the middle.
func TestCodeAttempts(t *testing.T) {
	unavailable := errors.New("the database is gone")
	for _, c := range []struct {
		answer error
		counts int
	}{
		{nil, 0},
		{domain.ErrSelfLink, 0}, // the patient's own code
		{domain.ErrInviteNotFound, 1},
		{context.Canceled, 1},
		{unavailable, 1},
	} {
		ctx, leave := context.WithCancel(context.Background())
		store := &careFake{acceptErr: c.answer, onAccept: leave}
		care := NewCare(store, nil, &pushLog{}, inline{}, slog.New(slog.NewTextHandler(io.Discard, nil)))
		if _, err := care.AcceptInvite(ctx, domain.Account{User: domain.User{ID: uuid.New()}}, "ABCD2345"); !errors.Is(err, c.answer) {
			t.Errorf("answer %v, want %v", err, c.answer)
		}
		if store.attempts != c.counts {
			t.Errorf("%v: %d attempts count, want %d", c.answer, store.attempts, c.counts)
		}
	}

	// A code that cannot be one is not looked for, and counts all the same.
	store := &careFake{onAccept: func() { t.Error("looked for in the database") }}
	care := NewCare(store, nil, &pushLog{}, inline{}, slog.New(slog.NewTextHandler(io.Discard, nil)))
	if _, err := care.AcceptInvite(context.Background(), domain.Account{}, "0000"); !errors.Is(err, domain.ErrInviteNotFound) || store.attempts != 1 {
		t.Errorf("a code of 4 characters: %v, %d attempts", err, store.attempts)
	}
}

func TestCareTellsTheOtherSide(t *testing.T) {
	ctx := context.Background()
	pid, patientUser, caregiver, clinician := uuid.New(), uuid.New(), uuid.New(), uuid.New()
	patient := domain.Account{User: domain.User{ID: patientUser}, PatientID: &pid}
	push := func(user uuid.UUID, event string) string { return user.String() + " " + event + " " + pid.String() }

	store := &careFake{link: domain.CaregiverLink{UserID: caregiver}}
	pushes := &pushLog{}
	care := NewCare(store, nil, pushes, inline{}, slog.New(slog.NewTextHandler(io.Discard, nil)))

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
	if _, err := care.UpdateCaregiver(ctx, patient, uuid.New(), domain.CaregiverChange{PermissionLevel: &full}, domain.RequestMeta{}); err != nil {
		t.Fatal(err)
	}
	pushes.expect(t, push(caregiver, CareEventPermissionChanged))
	store.levelChanged = false
	if _, err := care.UpdateCaregiver(ctx, patient, uuid.New(), domain.CaregiverChange{SetRelationship: true}, domain.RequestMeta{}); err != nil {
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
		if err := care.EndAssignment(ctx, c.by, uuid.New(), false, domain.RequestMeta{}); err != nil {
			t.Fatal(err)
		}
		pushes.expect(t, c.want...)
	}
}
