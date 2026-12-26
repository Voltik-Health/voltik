package service

import (
	"context"
	"crypto/rand"
	"errors"
	"io"
	"log/slog"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

// CareStore is what the care team needs from the database.
type CareStore interface {
	CreateCareInvite(ctx context.Context, patientID uuid.UUID, n domain.NewCareInvite, code string, expiresAt time.Time) (domain.CareInvite, error)
	ListPendingInvites(ctx context.Context, patientID uuid.UUID) ([]domain.CareInvite, error)
	CancelCareInvite(ctx context.Context, patientID, inviteID uuid.UUID) error
	AcceptCareInvite(ctx context.Context, userID uuid.UUID, code string, today time.Time) (domain.AcceptedInvite, error)
	ExpireCareInvites(ctx context.Context, now time.Time) (int64, error)
	ReserveCodeAttempt(ctx context.Context, userID uuid.UUID, kind string, now time.Time) (int64, error)
	ForgetCodeAttempt(ctx context.Context, id int64) error

	CareTeam(ctx context.Context, patientID uuid.UUID) (domain.CareTeam, error)
	UpdateCaregiver(ctx context.Context, patientID, linkID uuid.UUID, c domain.CaregiverChange, actor uuid.UUID, meta domain.RequestMeta) (domain.CaregiverLink, bool, error)
	RevokeCaregiver(ctx context.Context, patientID, linkID uuid.UUID, reason *string, actor uuid.UUID, meta domain.RequestMeta) (uuid.UUID, bool, error)
	LeaveCaregiving(ctx context.Context, userID, linkID uuid.UUID, meta domain.RequestMeta) (uuid.UUID, uuid.UUID, error)
	EndAssignment(ctx context.Context, a domain.Account, assignmentID uuid.UUID, transfer bool, today time.Time, meta domain.RequestMeta) (domain.EndedFollowUp, error)

	ListFollowedPatients(ctx context.Context, userID uuid.UUID, q domain.PatientListQuery, now time.Time, meta domain.RequestMeta) ([]domain.FollowedPatient, error)
	ListClinicianPatients(ctx context.Context, userID uuid.UUID, q domain.PatientListQuery, now time.Time, meta domain.RequestMeta) ([]domain.ClinicianPatient, error)
	OpenPatient(ctx context.Context, userID, patientID uuid.UUID, view domain.PatientView, meta domain.RequestMeta) (domain.PatientAccess, error)
	PatientProfile(ctx context.Context, patientID uuid.UUID) (domain.Patient, error)
	UpdateClinicalNotes(ctx context.Context, userID, patientID uuid.UUID, notes *string, meta domain.RequestMeta) (*string, time.Time, error)
	NextConsultation(ctx context.Context, assignmentID uuid.UUID, now time.Time) (*time.Time, error)
	CheckCursor(cursor string) error
	ListAlerts(ctx context.Context, patientID uuid.UUID, f domain.AlertFilter) ([]domain.Alert, string, error)
	ListCaregivingAlerts(ctx context.Context, userID uuid.UUID, f domain.AlertFilter, meta domain.RequestMeta) ([]domain.FollowedAlert, string, error)
	LatestReading(ctx context.Context, patientID uuid.UUID) (domain.GlucoseReading, error)
	GlucoseSeries(ctx context.Context, patientID uuid.UUID, from, to time.Time, bucket time.Duration) ([]domain.SeriesPoint, error)
	LatestHeartRate(ctx context.Context, patientID uuid.UUID) (domain.HeartRateSample, error)
	LatestPrediction(ctx context.Context, patientID uuid.UUID, since time.Time) (domain.GlucosePrediction, error)
	ListMeals(ctx context.Context, patientID uuid.UUID, from, to time.Time) ([]domain.Meal, error)
	ListInsulinLogs(ctx context.Context, patientID uuid.UUID, from, to time.Time) ([]domain.InsulinLog, []domain.InsulinDailyTotal, error)
	ListActivities(ctx context.Context, patientID uuid.UUID, from, to time.Time) ([]domain.Activity, error)
	ListReports(ctx context.Context, patientID uuid.UUID, limit int, cursor string) ([]domain.Report, string, error)

	ListEmergencyContacts(ctx context.Context, patientID uuid.UUID) ([]domain.EmergencyContact, error)
	CreateEmergencyContact(ctx context.Context, c domain.EmergencyContact) (domain.EmergencyContact, error)
	UpdateEmergencyContact(ctx context.Context, patientID, contactID uuid.UUID, apply func(*domain.EmergencyContact) error) (domain.EmergencyContact, error)
	DeleteEmergencyContact(ctx context.Context, patientID, contactID uuid.UUID) error
	ReorderEmergencyContacts(ctx context.Context, patientID uuid.UUID, ids []uuid.UUID) ([]domain.EmergencyContact, error)

	RedeemCompanyCode(ctx context.Context, patientID uuid.UUID, code string, today time.Time) error
	License(ctx context.Context, patientID uuid.UUID, today time.Time) (domain.License, error)
}

// Care runs the care team (DVT-87): invites, the caregivers' and clinicians'
// access to a patient, emergency contacts and the company licence.
type Care struct {
	store      CareStore
	history    *History // the statistics and the reports of the patients clinicians follow
	notifier   Notifier
	background Background // sends the notifications
	log        *slog.Logger
	now        func() time.Time
	random     io.Reader // the source of the invite codes
}

func NewCare(store CareStore, history *History, notifier Notifier, background Background, log *slog.Logger) *Care {
	return &Care{store: store, history: history, notifier: notifier, background: background, log: log, now: time.Now, random: rand.Reader}
}

// forgetTimeout is how long taking back a code attempt may last.
const forgetTimeout = 5 * time.Second

// Pushes about the care team (care_team_changed in the contract).
const (
	PushCareTeamChanged = "care_team_changed"

	CareEventCaregiverJoined   = "caregiver_joined"
	CareEventClinicianJoined   = "clinician_joined"
	CareEventCaregiverLeft     = "caregiver_left"
	CareEventFollowUpEnded     = "follow_up_ended"
	CareEventPermissionChanged = "permission_changed"
	CareEventCaregiverRevoked  = "caregiver_revoked"
)

// tell sends a care_team_changed push to the user, in the background.
func (c *Care) tell(userID uuid.UUID, event string, patientID uuid.UUID) {
	c.background.Go("care-team-changed", func() {
		c.notifier.Notify(context.Background(), []uuid.UUID{userID}, map[string]string{
			"type": PushCareTeamChanged, "event": event, "patient_id": patientID.String(),
		})
	})
}

// --- Invites (UC055–UC061) ---------------------------------------------------

// CreateInvite gives the patient a code for a caregiver or a clinician.
func (c *Care) CreateInvite(ctx context.Context, a domain.Account, n domain.NewCareInvite) (domain.CareInvite, error) {
	pid, err := patientOf(a)
	if err != nil {
		return domain.CareInvite{}, err
	}
	n.Normalize()
	if err := n.Validate(); err != nil {
		return domain.CareInvite{}, err
	}
	for range domain.InviteCodeTries {
		code, err := domain.NewInviteCode(c.random)
		if err != nil {
			return domain.CareInvite{}, err
		}
		inv, err := c.store.CreateCareInvite(ctx, pid, n, code, c.now().Add(domain.InviteValidity))
		if errors.Is(err, domain.ErrInviteCodeTaken) {
			continue
		}
		return inv, err
	}
	return domain.CareInvite{}, errors.New("care invite: every code drawn was taken")
}

// ListInvites returns the patient's pending invites.
func (c *Care) ListInvites(ctx context.Context, a domain.Account) ([]domain.CareInvite, error) {
	pid, err := patientOf(a)
	if err != nil {
		return nil, err
	}
	return c.store.ListPendingInvites(ctx, pid)
}

// CancelInvite deletes a pending invite.
func (c *Care) CancelInvite(ctx context.Context, a domain.Account, inviteID uuid.UUID) error {
	pid, err := patientOf(a)
	if err != nil {
		return err
	}
	return c.store.CancelCareInvite(ctx, pid, inviteID)
}

// AcceptInvite links the caller to the patient of the code, and tells the patient.
func (c *Care) AcceptInvite(ctx context.Context, a domain.Account, code string) (domain.AcceptedInvite, error) {
	if err := domain.CheckCodeLength(code, domain.MaxInviteCodeInput); err != nil {
		return domain.AcceptedInvite{}, err
	}
	code = domain.NormalizeCode(code)
	if code == "" {
		return domain.AcceptedInvite{}, domain.Invalid("code", "must not be blank")
	}
	var acc domain.AcceptedInvite
	err := c.tryCode(ctx, a.ID, domain.CodeKindCareInvite, func() (err error) {
		if !domain.ValidInviteCode(code) {
			return domain.ErrInviteNotFound
		}
		acc, err = c.store.AcceptCareInvite(ctx, a.ID, code, domain.LisbonDate(c.now()))
		return err
	})
	if err != nil {
		return domain.AcceptedInvite{}, err
	}
	event := CareEventCaregiverJoined
	if acc.Type == domain.InviteProfessional {
		event = CareEventClinicianJoined
	}
	c.tell(acc.PatientUserID, event, acc.PatientID)
	return acc, nil
}

// ExpireInvites is the hourly job of UC061.
func (c *Care) ExpireInvites(ctx context.Context) {
	n, err := c.store.ExpireCareInvites(ctx, c.now())
	if err != nil {
		c.log.Error("care invites: could not expire them", "error", err)
		return
	}
	if n > 0 {
		c.log.Info("care invites expired", "count", n)
	}
}

// --- Wrong codes (UC034 A4) --------------------------------------------------

// tryCode runs try, which looks for a code, as one of the 10 attempts a user
// has in an hour (429 when there are none left). The attempt is saved before
// the code is tried, so requests at the same time cannot pass the limit, and
// taken back only when the code was right. An attempt whose answer never came
// (the caller left, the database failed) counts as a wrong code.
func (c *Care) tryCode(ctx context.Context, userID uuid.UUID, kind string, try func() error) error {
	attempt, err := c.store.ReserveCodeAttempt(ctx, userID, kind, c.now())
	if err != nil {
		return err
	}
	err = try()
	if err == nil || errors.Is(err, domain.ErrSelfLink) || errors.Is(err, domain.ErrAlreadyLicensed) {
		// Even if the caller has left: the code was used, so it must not count.
		ctx, cancel := context.WithTimeout(context.WithoutCancel(ctx), forgetTimeout)
		defer cancel()
		if ferr := c.store.ForgetCodeAttempt(ctx, attempt); ferr != nil {
			c.log.Warn("codes: a right code still counts as an attempt", "kind", kind, "error", ferr)
		}
	}
	return err
}

// --- The patient's care team (UC063–UC065, UC140) -----------------------------

// Team returns the patient's caregivers and clinicians.
func (c *Care) Team(ctx context.Context, a domain.Account) (domain.CareTeam, error) {
	pid, err := patientOf(a)
	if err != nil {
		return domain.CareTeam{}, err
	}
	return c.store.CareTeam(ctx, pid)
}

// UpdateCaregiver changes a caregiver's level or relationship (UC063). The
// caregiver is told when the level changes.
func (c *Care) UpdateCaregiver(ctx context.Context, a domain.Account, linkID uuid.UUID, change domain.CaregiverChange, meta domain.RequestMeta) (domain.CaregiverLink, error) {
	pid, err := patientOf(a)
	if err != nil {
		return domain.CaregiverLink{}, err
	}
	change.Normalize()
	if err := change.Validate(); err != nil {
		return domain.CaregiverLink{}, err
	}
	link, levelChanged, err := c.store.UpdateCaregiver(ctx, pid, linkID, change, a.ID, meta)
	if err != nil {
		return domain.CaregiverLink{}, err
	}
	if levelChanged {
		c.tell(link.UserID, CareEventPermissionChanged, pid)
	}
	return link, nil
}

// RevokeCaregiver ends a caregiver's access at once (UC064).
func (c *Care) RevokeCaregiver(ctx context.Context, a domain.Account, linkID uuid.UUID, reason *string, meta domain.RequestMeta) error {
	pid, err := patientOf(a)
	if err != nil {
		return err
	}
	reason, err = domain.RevocationReason(reason)
	if err != nil {
		return err
	}
	caregiver, revoked, err := c.store.RevokeCaregiver(ctx, pid, linkID, reason, a.ID, meta)
	if err != nil {
		return err
	}
	if revoked {
		c.tell(caregiver, CareEventCaregiverRevoked, pid)
	}
	return nil
}

// LeaveCaregiving ends the caller's own link (UC065); the patient is told.
func (c *Care) LeaveCaregiving(ctx context.Context, a domain.Account, linkID uuid.UUID, meta domain.RequestMeta) error {
	pid, patientUser, err := c.store.LeaveCaregiving(ctx, a.ID, linkID, meta)
	if err != nil {
		return err
	}
	c.tell(patientUser, CareEventCaregiverLeft, pid)
	return nil
}

// EndAssignment ends or transfers a clinical follow-up (UC140); the other
// side is told (both, when an admin ends it).
func (c *Care) EndAssignment(ctx context.Context, a domain.Account, assignmentID uuid.UUID, transfer bool, meta domain.RequestMeta) error {
	ended, err := c.store.EndAssignment(ctx, a, assignmentID, transfer, domain.LisbonDate(c.now()), meta)
	if err != nil {
		return err
	}
	for _, user := range []uuid.UUID{ended.PatientUserID, ended.ProfessionalUserID} {
		if user != a.ID {
			c.tell(user, CareEventFollowUpEnded, ended.PatientID)
		}
	}
	return nil
}
