package handler_test

import (
	"context"
	"fmt"
	"io"
	"log/slog"
	"net/http"
	"slices"
	"strings"
	"sync"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/auth"
	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/handler"
	"github.com/voltik/voltik/backend/internal/jobs"
	"github.com/voltik/voltik/backend/internal/service"
)

// The care team with the database simulated in memory (DVT-87). These tests
// need no PostgreSQL: they drive the real router, services and domain rules
// over memCare, a small in-memory stand-in for the repository. They check
// the requests and answers, the validation, who sees what and what the
// audit log records. The SQL itself is checked by the integration tests,
// which need the database.

// memReading is the latest glucose of every patient: a critical low.
const memReading = 48

// memCare stands in for the database. A method the tests do not reach is the
// one of the embedded nil interface, and panics.
type memCare struct {
	service.CareStore

	mu          sync.Mutex
	accounts    map[uuid.UUID]domain.Account
	patients    map[uuid.UUID]domain.PatientCard
	invites     []domain.CareInvite
	used        map[uuid.UUID]bool // invites accepted
	links       []domain.CaregiverLink
	assignments []domain.ClinicianAssignment
	attempts    map[int64]memAttempt // codes tried that were not right
	lastAttempt int64
	audits      []string // "operation patient actor"
	notes       map[uuid.UUID]*string
	contacts    map[uuid.UUID][]domain.EmergencyContact
	notices     map[uuid.UUID][]string // the numbers each patient's notices went to
	reports     map[uuid.UUID][]domain.Report
	codes       map[string]string // company code → status
	licensed    map[uuid.UUID]bool
	forecastAge time.Duration // how old every patient's latest forecast is
}

type memAttempt struct {
	userID uuid.UUID
	kind   string
	at     time.Time
}

func (m *memCare) LoadAccount(_ context.Context, id uuid.UUID) (domain.Account, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	a, ok := m.accounts[id]
	if !ok {
		return a, domain.ErrNotFound
	}
	return a, nil
}

// audit records the operation. A test takes less than domain.AuditReadWindow,
// so a repeated read adds nothing.
func (m *memCare) audit(operation string, patientID, actor uuid.UUID) {
	row := operation + " " + patientID.String() + " " + actor.String()
	if domain.AuditIsRead(operation) && slices.Contains(m.audits, row) {
		return
	}
	m.audits = append(m.audits, row)
}

// audited counts the audit rows of the operation on the patient by the actor.
func (m *memCare) audited(operation string, patientID, actor uuid.UUID) int {
	m.mu.Lock()
	defer m.mu.Unlock()
	n := 0
	for _, a := range m.audits {
		if a == operation+" "+patientID.String()+" "+actor.String() {
			n++
		}
	}
	return n
}

// --- Invites and the care team ---

func (m *memCare) CreateCareInvite(_ context.Context, patientID uuid.UUID, n domain.NewCareInvite, code string, expiresAt time.Time) (domain.CareInvite, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	inv := domain.CareInvite{ID: uuid.New(), PatientID: patientID, Type: n.Type, Code: code, PermissionLevel: n.PermissionLevel,
		Relationship: n.Relationship, ExpiresAt: expiresAt, CreatedAt: time.Now()}
	m.invites = append(m.invites, inv)
	return inv, nil
}

func (m *memCare) ListPendingInvites(_ context.Context, patientID uuid.UUID) ([]domain.CareInvite, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	var out []domain.CareInvite
	for _, inv := range m.invites {
		if inv.PatientID == patientID && !m.used[inv.ID] {
			out = append(out, inv)
		}
	}
	return out, nil
}

func (m *memCare) AcceptCareInvite(_ context.Context, userID uuid.UUID, code string, today time.Time) (domain.AcceptedInvite, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	for _, inv := range m.invites {
		if inv.Code != code || m.used[inv.ID] {
			continue
		}
		p := m.patients[inv.PatientID]
		if p.UserID == userID {
			return domain.AcceptedInvite{}, domain.ErrSelfLink
		}
		out := domain.AcceptedInvite{Type: inv.Type, PatientID: p.PatientID, PatientUserID: p.UserID, PatientFullName: p.FullName,
			PermissionLevel: inv.PermissionLevel}
		if inv.Type == domain.InviteCaregiver {
			now := time.Now()
			link := domain.CaregiverLink{ID: uuid.New(), PatientID: p.PatientID, UserID: userID, FullName: m.accounts[userID].FullName,
				Relationship: inv.Relationship, PermissionLevel: *inv.PermissionLevel, Status: domain.LinkActive, LinkedAt: &now}
			m.links = append(m.links, link)
			out.LinkID = &link.ID
		} else {
			if !m.accounts[userID].HasRole(domain.RoleHealthProfessional) {
				return domain.AcceptedInvite{}, domain.ErrInviteNotFound
			}
			a := domain.ClinicianAssignment{ID: uuid.New(), PatientID: p.PatientID, ProfessionalID: uuid.New(), ProfessionalUserID: userID,
				FullName: m.accounts[userID].FullName, Specialty: "endocrinology", SpecialtyLabel: "Endocrinologia",
				Status: domain.AssignmentActive, StartDate: today}
			m.assignments = append(m.assignments, a)
			out.AssignmentID = &a.ID
		}
		m.used[inv.ID] = true
		return out, nil
	}
	return domain.AcceptedInvite{}, domain.ErrInviteNotFound
}

func (m *memCare) ReserveCodeAttempt(_ context.Context, userID uuid.UUID, kind string, now time.Time) (int64, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	n := 0
	var oldest *time.Time
	for _, a := range m.attempts {
		if a.userID == userID && a.kind == kind && a.at.After(now.Add(-domain.FailedCodeWindow)) {
			if n++; oldest == nil || a.at.Before(*oldest) {
				oldest = &a.at
			}
		}
	}
	if err := domain.CodeAttemptAllowed(n, oldest, now); err != nil {
		return 0, err
	}
	m.lastAttempt++
	m.attempts[m.lastAttempt] = memAttempt{userID, kind, now}
	return m.lastAttempt, nil
}

func (m *memCare) ForgetCodeAttempt(_ context.Context, id int64) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	delete(m.attempts, id)
	return nil
}

func (m *memCare) CareTeam(_ context.Context, patientID uuid.UUID) (domain.CareTeam, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	var team domain.CareTeam
	for _, l := range m.links {
		if l.PatientID == patientID && l.Status == domain.LinkActive {
			team.Caregivers = append(team.Caregivers, l)
		}
	}
	for _, a := range m.assignments {
		if a.PatientID == patientID && a.Status == domain.AssignmentActive {
			team.Clinicians = append(team.Clinicians, a)
		}
	}
	return team, nil
}

func (m *memCare) link(patientID, linkID uuid.UUID) *domain.CaregiverLink {
	for i := range m.links {
		if m.links[i].ID == linkID && m.links[i].PatientID == patientID {
			return &m.links[i]
		}
	}
	return nil
}

func (m *memCare) UpdateCaregiver(_ context.Context, patientID, linkID uuid.UUID, c domain.CaregiverChange, actor uuid.UUID, _ domain.RequestMeta) (domain.CaregiverLink, bool, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	l := m.link(patientID, linkID)
	if l == nil {
		return domain.CaregiverLink{}, false, domain.ErrNotFound
	}
	changed := c.PermissionLevel != nil && *c.PermissionLevel != l.PermissionLevel
	if c.PermissionLevel != nil {
		l.PermissionLevel = *c.PermissionLevel
	}
	if c.SetRelationship {
		l.Relationship = c.Relationship
	}
	if changed {
		m.audit(domain.AuditCaregiverLevelChanged, patientID, actor)
	}
	return *l, changed, nil
}

func (m *memCare) RevokeCaregiver(_ context.Context, patientID, linkID uuid.UUID, reason *string, actor uuid.UUID, _ domain.RequestMeta) (uuid.UUID, bool, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	l := m.link(patientID, linkID)
	if l == nil {
		return uuid.Nil, false, domain.ErrNotFound
	}
	if l.Status == domain.LinkRevoked {
		return l.UserID, false, nil
	}
	now := time.Now()
	l.Status, l.RevokedAt, l.RevocationReason = domain.LinkRevoked, &now, reason
	m.audit(domain.AuditCaregiverRevoked, patientID, actor)
	return l.UserID, true, nil
}

func (m *memCare) LeaveCaregiving(_ context.Context, userID, linkID uuid.UUID, _ domain.RequestMeta) (uuid.UUID, uuid.UUID, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	for i := range m.links {
		if l := &m.links[i]; l.ID == linkID && l.UserID == userID && l.Status == domain.LinkActive {
			now := time.Now()
			l.Status, l.RevokedAt = domain.LinkRevoked, &now
			m.audit(domain.AuditCaregiverRevoked, l.PatientID, userID)
			return l.PatientID, m.patients[l.PatientID].UserID, nil
		}
	}
	return uuid.Nil, uuid.Nil, domain.ErrNotFound
}

func (m *memCare) EndAssignment(_ context.Context, a domain.Account, assignmentID uuid.UUID, transfer bool, today time.Time, _ domain.RequestMeta) (domain.EndedFollowUp, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	for i := range m.assignments {
		as := &m.assignments[i]
		p := m.patients[as.PatientID]
		if as.ID != assignmentID || as.Status != domain.AssignmentActive ||
			(a.ID != p.UserID && a.ID != as.ProfessionalUserID && !a.HasRole(domain.RoleAdmin)) {
			continue
		}
		as.Status, as.EndDate = "completed", &today
		if transfer {
			as.Status = "transferred"
		}
		m.audit(domain.AuditFollowUpEnded, p.PatientID, a.ID)
		return domain.EndedFollowUp{PatientID: p.PatientID, PatientUserID: p.UserID, ProfessionalUserID: as.ProfessionalUserID}, nil
	}
	return domain.EndedFollowUp{}, domain.ErrNotFound
}

// --- Followed patients ---

// access is how the user reaches the patient, as OpenPatient reads it.
func (m *memCare) access(userID, patientID uuid.UUID) (domain.PatientAccess, bool) {
	p, ok := m.patients[patientID]
	if !ok {
		return domain.PatientAccess{}, false
	}
	acc := domain.PatientAccess{PatientCard: p}
	for _, l := range m.links {
		if l.PatientID == patientID && l.UserID == userID && l.Status == domain.LinkActive {
			acc.LinkID, acc.PermissionLevel = &l.ID, l.PermissionLevel
		}
	}
	for _, a := range m.assignments {
		if a.PatientID == patientID && a.ProfessionalUserID == userID && a.Status == domain.AssignmentActive {
			acc.AssignmentID, acc.AssignmentStartDate = &a.ID, a.StartDate
		}
	}
	return acc, true
}

func (m *memCare) OpenPatient(_ context.Context, userID, patientID uuid.UUID, view domain.PatientView, _ domain.RequestMeta) (domain.PatientAccess, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	acc, ok := m.access(userID, patientID)
	if !ok {
		return acc, domain.ErrNotFound
	}
	operations, err := acc.Open(view)
	if err != nil {
		return acc, err
	}
	for _, op := range operations {
		m.audit(op, patientID, userID)
	}
	return acc, nil
}

func memSnapshot(p domain.PatientCard) *domain.GlucoseSnapshot {
	return domain.SnapshotOf(domain.GlucoseReading{ValueMgDl: memReading, Trend: "falling", MeasuredAt: time.Now().Add(-time.Minute)}, p.Thresholds)
}

func (m *memCare) ListFollowedPatients(_ context.Context, userID uuid.UUID, _ domain.PatientListQuery, now time.Time, _ domain.RequestMeta) ([]domain.FollowedPatient, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	var out []domain.FollowedPatient
	for _, l := range m.links {
		if l.UserID != userID || l.Status != domain.LinkActive {
			continue
		}
		p := m.patients[l.PatientID]
		f := domain.FollowedPatient{LinkID: l.ID, PatientID: p.PatientID, FullName: p.FullName, PermissionLevel: l.PermissionLevel,
			LinkedAt: *l.LinkedAt, PendingAlerts: 1, PendingCriticalAlerts: 1}
		if domain.ShowsValues(l.PermissionLevel) {
			f.LatestGlucose = memSnapshot(p)
			f.RecentSeries = []domain.SeriesPoint{{BucketStart: now.Add(-15 * time.Minute), Mean: memReading, Min: memReading, Max: memReading, Count: 1}}
			m.audit(domain.AuditRealtimeGlucoseView, p.PatientID, userID)
		}
		out = append(out, f)
	}
	return out, nil
}

func (m *memCare) ListClinicianPatients(_ context.Context, userID uuid.UUID, _ domain.PatientListQuery, _ time.Time, _ domain.RequestMeta) ([]domain.ClinicianPatient, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	var out []domain.ClinicianPatient
	for _, a := range m.assignments {
		if a.ProfessionalUserID != userID || a.Status != domain.AssignmentActive {
			continue
		}
		p := m.patients[a.PatientID]
		tir, tbr := 80.0, 20.0
		out = append(out, domain.ClinicianPatient{AssignmentID: a.ID, PatientID: p.PatientID, FullName: p.FullName, BirthDate: p.BirthDate,
			DiabetesType: "type_1", StartDate: a.StartDate, LatestGlucose: memSnapshot(p), TimeInRange: &tir, TimeBelowRange: &tbr,
			PendingAlerts: 1})
		m.audit(domain.AuditRealtimeGlucoseView, p.PatientID, userID)
	}
	return out, nil
}

func (m *memCare) PatientProfile(_ context.Context, patientID uuid.UUID) (domain.Patient, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	p := m.patients[patientID]
	return domain.Patient{ID: p.PatientID, UserID: p.UserID, BirthDate: p.BirthDate, DiabetesType: "type_1", Thresholds: p.Thresholds,
		ClinicalNotes: m.notes[patientID]}, nil
}

func (m *memCare) UpdateClinicalNotes(_ context.Context, userID, patientID uuid.UUID, notes *string, _ domain.RequestMeta) (*string, time.Time, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	if acc, ok := m.access(userID, patientID); !ok || acc.AssignmentID == nil {
		return nil, time.Time{}, domain.ErrNotFound
	}
	m.notes[patientID] = notes
	m.audit(domain.AuditClinicalNotesChange, patientID, userID)
	return notes, time.Now(), nil
}

func (m *memCare) NextConsultation(context.Context, uuid.UUID, time.Time) (*time.Time, error) {
	return nil, nil
}

func (m *memCare) CheckCursor(string) error { return nil }

func (m *memCare) ListAlerts(_ context.Context, patientID uuid.UUID, _ domain.AlertFilter) ([]domain.Alert, string, error) {
	v := memReading
	return []domain.Alert{{ID: uuid.New(), PatientID: patientID, Type: "critical_low", Severity: "critical",
		Title: "Glicemia muito baixa", Message: "Às 14:05 a glicemia estava em 48 mg/dL.", TriggeredAt: time.Now().Add(-time.Minute),
		AckStatus: "pending", SourceValueMgDl: &v, CreatedAt: time.Now()}}, "", nil
}

func (m *memCare) ListCaregivingAlerts(ctx context.Context, userID uuid.UUID, f domain.AlertFilter, _ domain.RequestMeta) ([]domain.FollowedAlert, string, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	var out []domain.FollowedAlert
	for _, l := range m.links {
		if l.UserID != userID || l.Status != domain.LinkActive {
			continue
		}
		alerts, _, _ := m.ListAlerts(ctx, l.PatientID, f)
		for _, a := range alerts {
			out = append(out, domain.FollowedAlert{PatientName: m.patients[l.PatientID].FullName, PermissionLevel: l.PermissionLevel, Alert: a})
		}
		m.audit(domain.AuditRealtimeGlucoseView, l.PatientID, userID)
	}
	return out, "", nil
}

func (m *memCare) LatestReading(_ context.Context, patientID uuid.UUID) (domain.GlucoseReading, error) {
	return domain.GlucoseReading{PatientID: patientID, ValueMgDl: memReading, Trend: "falling", MeasuredAt: time.Now().Add(-time.Minute)}, nil
}

func (m *memCare) GlucoseSeries(_ context.Context, _ uuid.UUID, from, _ time.Time, _ time.Duration) ([]domain.SeriesPoint, error) {
	return []domain.SeriesPoint{{BucketStart: from, Mean: memReading, Min: memReading, Max: memReading, Count: 1}}, nil
}

func (m *memCare) LatestHeartRate(context.Context, uuid.UUID) (domain.HeartRateSample, error) {
	return domain.HeartRateSample{}, domain.ErrNotFound
}

func (m *memCare) LatestPrediction(_ context.Context, patientID uuid.UUID, since time.Time) (domain.GlucosePrediction, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	made := time.Now().Add(-m.forecastAge)
	if made.Before(since) {
		return domain.GlucosePrediction{}, domain.ErrNotFound
	}
	return domain.GlucosePrediction{ID: 7, PatientID: patientID, HorizonMinutes: 30, PredictedMgDl: 44, CiLowMgDl: 40, CiHighMgDl: 52,
		PredictedRisk: domain.RiskImminentHypo, ModelVersion: "test", BasedOnMeasuredAt: &made, CreatedAt: made}, nil
}

func (m *memCare) ListMeals(context.Context, uuid.UUID, time.Time, time.Time) ([]domain.Meal, error) {
	return nil, nil
}

func (m *memCare) ListInsulinLogs(context.Context, uuid.UUID, time.Time, time.Time) ([]domain.InsulinLog, []domain.InsulinDailyTotal, error) {
	return nil, nil, nil
}

func (m *memCare) ListActivities(context.Context, uuid.UUID, time.Time, time.Time) ([]domain.Activity, error) {
	return nil, nil
}

func (m *memCare) ListReports(context.Context, uuid.UUID, int, string) ([]domain.Report, string, error) {
	return nil, "", nil
}

// forecastIsFrom makes every patient's latest forecast that old.
func (m *memCare) forecastIsFrom(age time.Duration) {
	m.mu.Lock()
	defer m.mu.Unlock()
	m.forecastAge = age
}

// memHistory gives the statistics of the clinical record.
type memHistory struct {
	service.HistoryStore
	m *memCare
}

func (h memHistory) PatientCard(_ context.Context, patientID uuid.UUID) (domain.PatientCard, error) {
	h.m.mu.Lock()
	defer h.m.mu.Unlock()
	return h.m.patients[patientID], nil
}

func (memHistory) ReadingPoints(_ context.Context, _ uuid.UUID, from, _ time.Time) ([]domain.Point, error) {
	return []domain.Point{{At: from, Value: 120}, {At: from.Add(time.Hour), Value: memReading}}, nil
}

func (memHistory) ActiveMinutes(context.Context, uuid.UUID, time.Time, time.Time) (int, error) {
	return 0, nil
}

func (memHistory) HasActiveConsent(context.Context, uuid.UUID, string) (bool, error) {
	return false, nil
}

func (h memHistory) CreateReport(_ context.Context, r domain.Report) (domain.Report, error) {
	h.m.mu.Lock()
	defer h.m.mu.Unlock()
	if len(h.m.reports[r.PatientID]) >= domain.MaxReportsPerDay {
		return r, domain.RateLimited("At most 20 reports can be created for a patient in 24 hours.", time.Hour)
	}
	r.ID, r.CreatedAt = uuid.New(), time.Now()
	h.m.reports[r.PatientID] = append(h.m.reports[r.PatientID], r)
	return r, nil
}

// --- Emergency contacts ---

func (m *memCare) ListEmergencyContacts(_ context.Context, patientID uuid.UUID) ([]domain.EmergencyContact, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	return slices.Clone(m.contacts[patientID]), nil
}

func (m *memCare) CreateEmergencyContact(_ context.Context, c domain.EmergencyContact) (domain.EmergencyContact, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	list := m.contacts[c.PatientID]
	if len(list) >= domain.MaxEmergencyContacts {
		return c, domain.ErrContactLimitReached
	}
	if slices.ContainsFunc(list, func(o domain.EmergencyContact) bool { return o.Phone == c.Phone }) {
		return c, domain.ErrContactPhoneExists
	}
	c.ID, c.CallPriority, c.CreatedAt, c.UpdatedAt = uuid.New(), len(list)+1, time.Now(), time.Now()
	m.contacts[c.PatientID] = append(list, c)
	if c.NotifyBySMS {
		m.notice(c)
	}
	return c, nil
}

// notice sends the notice to the contact, within the limits of a day.
func (m *memCare) notice(c domain.EmergencyContact) {
	sent, toNumber := m.notices[c.PatientID], 0
	for _, phone := range sent {
		if phone == c.Phone {
			toNumber++
		}
	}
	if domain.NoticeAllowed(len(sent), toNumber) {
		m.notices[c.PatientID] = append(sent, c.Phone)
	}
}

func (m *memCare) UpdateEmergencyContact(_ context.Context, patientID, contactID uuid.UUID, apply func(*domain.EmergencyContact) error) (domain.EmergencyContact, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	for i, before := range m.contacts[patientID] {
		if before.ID != contactID {
			continue
		}
		after := before
		if err := apply(&after); err != nil {
			return before, err
		}
		if slices.ContainsFunc(m.contacts[patientID], func(o domain.EmergencyContact) bool { return o.ID != contactID && o.Phone == after.Phone }) {
			return before, domain.ErrContactPhoneExists
		}
		m.contacts[patientID][i] = after
		if domain.NeedsNotice(before, after) {
			m.notice(after)
		}
		return after, nil
	}
	return domain.EmergencyContact{}, domain.ErrNotFound
}

func (m *memCare) DeleteEmergencyContact(_ context.Context, patientID, contactID uuid.UUID) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	list := m.contacts[patientID]
	i := slices.IndexFunc(list, func(c domain.EmergencyContact) bool { return c.ID == contactID })
	if i < 0 {
		return domain.ErrNotFound
	}
	list = slices.Delete(list, i, i+1)
	for j := range list {
		list[j].CallPriority = j + 1
	}
	m.contacts[patientID] = list
	return nil
}

func (m *memCare) ReorderEmergencyContacts(_ context.Context, patientID uuid.UUID, ids []uuid.UUID) ([]domain.EmergencyContact, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	list := m.contacts[patientID]
	if len(ids) != len(list) {
		return nil, domain.ErrListOutdated
	}
	out := make([]domain.EmergencyContact, 0, len(ids))
	for i, id := range ids {
		j := slices.IndexFunc(list, func(c domain.EmergencyContact) bool { return c.ID == id })
		if j < 0 {
			return nil, domain.ErrListOutdated
		}
		c := list[j]
		c.CallPriority = i + 1
		out = append(out, c)
	}
	m.contacts[patientID] = out
	return slices.Clone(out), nil
}

// --- The company licence ---

func (m *memCare) RedeemCompanyCode(_ context.Context, patientID uuid.UUID, code string, _ time.Time) error {
	m.mu.Lock()
	defer m.mu.Unlock()
	if m.licensed[patientID] {
		return domain.ErrAlreadyLicensed
	}
	switch m.codes[code] {
	case "available":
		m.codes[code], m.licensed[patientID] = "used", true
		return nil
	case "used", "expired":
		return domain.ErrCodeUnavailable
	}
	return domain.ErrCodeNotFound // unknown or revoked
}

func (m *memCare) License(_ context.Context, patientID uuid.UUID, today time.Time) (domain.License, error) {
	m.mu.Lock()
	defer m.mu.Unlock()
	var company *domain.CompanyLicense
	if m.licensed[patientID] {
		company = &domain.CompanyLicense{CompanyName: "Transportes Atlântico, S.A.", ContractEndDate: today.AddDate(0, 9, 0),
			ActivatedAt: time.Now(), Active: true}
	}
	return domain.LicenseOf(company, nil, "Plano Gratuito", 2), nil
}

// --- The API over memCare ---

// memPushes keeps the pushes, which the service sends in the background.
type memPushes struct {
	mu   sync.Mutex
	sent []string // "user event"
}

func (p *memPushes) Notify(_ context.Context, userIDs []uuid.UUID, data map[string]string) {
	p.mu.Lock()
	defer p.mu.Unlock()
	for _, u := range userIDs {
		p.sent = append(p.sent, u.String()+" "+data["event"])
	}
}

// waitPush waits up to a second for the push of the event to the user.
func (p *memPushes) waitPush(t *testing.T, userID uuid.UUID, event string) {
	t.Helper()
	for deadline := time.Now().Add(time.Second); time.Now().Before(deadline); time.Sleep(5 * time.Millisecond) {
		p.mu.Lock()
		found := slices.Contains(p.sent, userID.String()+" "+event)
		p.mu.Unlock()
		if found {
			return
		}
	}
	t.Fatalf("no %s push to %s", event, userID)
}

type memAPI struct {
	store  *memCare
	pushes *memPushes
	tokens *auth.Tokens
	router http.Handler
}

func newMemAPI(t *testing.T) *memAPI {
	t.Helper()
	m := &memCare{accounts: map[uuid.UUID]domain.Account{}, patients: map[uuid.UUID]domain.PatientCard{}, used: map[uuid.UUID]bool{},
		attempts: map[int64]memAttempt{}, notes: map[uuid.UUID]*string{}, contacts: map[uuid.UUID][]domain.EmergencyContact{},
		notices: map[uuid.UUID][]string{}, reports: map[uuid.UUID][]domain.Report{},
		codes: map[string]string{}, licensed: map[uuid.UUID]bool{}}
	log := slog.New(slog.NewTextHandler(io.Discard, nil))
	pushes := &memPushes{}
	tokens := auth.NewTokens([]byte(testSecret), "local")
	history := service.NewHistory(memHistory{m: m}, nil, quiet{}, nil, log)
	router := handler.NewRouter(handler.Deps{Log: log, Environment: "local", Version: "test", Tokens: tokens, Accounts: m,
		History: history, Care: service.NewCare(m, history, pushes, jobs.NewBackground(log), log)})
	return &memAPI{store: m, pushes: pushes, tokens: tokens, router: router}
}

// user adds an account (with a patient profile when patient is true) and
// returns a client signed in as it.
func (a *memAPI) user(t *testing.T, name string, patient bool, roles ...domain.Role) (*client, domain.Account) {
	t.Helper()
	a.store.mu.Lock()
	defer a.store.mu.Unlock()
	acc := domain.Account{User: domain.User{ID: uuid.New(), FullName: name, AccountStatus: domain.AccountActive}, Roles: roles}
	if patient {
		pid := uuid.New()
		acc.PatientID = &pid
		acc.Roles = append(acc.Roles, domain.RolePatient)
		a.store.patients[pid] = domain.PatientCard{PatientID: pid, UserID: acc.ID, FullName: name,
			BirthDate: time.Date(1968, 3, 2, 0, 0, 0, 0, time.UTC), Thresholds: domain.DefaultThresholds}
	}
	a.store.accounts[acc.ID] = acc
	token, _, err := a.tokens.Issue(acc.ID)
	if err != nil {
		t.Fatal(err)
	}
	return &client{t: t, api: a.router, token: token}, acc
}

// --- Tests ---

func TestMemoryCareInvitesAndTeam(t *testing.T) {
	api := newMemAPI(t)
	manuel, manuelAcc := api.user(t, "Manuel Sousa", true)
	joana, _ := api.user(t, "Joana Reis", true)
	ana, anaAcc := api.user(t, "Ana Sousa", false)
	bruno, brunoAcc := api.user(t, "Bruno Reis", false)
	rita, ritaAcc := api.user(t, "Rita Matos", false, domain.RoleHealthProfessional)
	audited := func(operation string, by domain.Account) int {
		return api.store.audited(operation, *manuelAcc.PatientID, by.ID)
	}

	// The patient's invite: 8 characters of the alphabet, valid for 72 hours.
	created := manuel.must(201, "POST", "/v1/me/care-invites",
		`{"invite_type":"caregiver","permission_level":"alerts_only","relationship":" Filha "}`)
	code := created["code"].(string)
	if len(code) != 8 || strings.Trim(code, domain.InviteCodeAlphabet) != "" || created["relationship"] != "Filha" {
		t.Fatalf("invite: %v", created)
	}
	if expires, err := time.Parse(time.RFC3339, created["expires_at"].(string)); err != nil || time.Until(expires) < 71*time.Hour {
		t.Fatalf("expires at %v", created["expires_at"])
	}
	for _, body := range []string{
		`{"invite_type":"caregiver"}`,
		`{"invite_type":"health_professional","permission_level":"alerts_only"}`,
		`{"invite_type":"health_professional","relationship":"Médica"}`,
		`{"invite_type":"neighbour","permission_level":"alerts_only"}`,
	} {
		expectCode(t, manuel, 400, "validation_failed", "POST", "/v1/me/care-invites", body)
	}
	expectCode(t, ana, 404, "patient_profile_not_found", "POST", "/v1/me/care-invites", `{"invite_type":"health_professional"}`)
	if n := len(items(manuel.must(200, "GET", "/v1/me/care-invites", ""))); n != 1 {
		t.Fatalf("pending invites: %d", n)
	}

	// Accepting: case, spaces and dashes do not matter, and the patient is told.
	accepted := ana.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+strings.ToLower(code[:4]+" - "+code[4:])+`"}`)
	if accepted["link_id"] == nil || accepted["permission_level"] != "alerts_only" {
		t.Fatalf("accepted: %v", accepted)
	}
	api.pushes.waitPush(t, manuelAcc.ID, service.CareEventCaregiverJoined)
	own := invite(manuel, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)
	expectCode(t, manuel, 422, "self_link", "POST", "/v1/care-invites/accept", `{"code":"`+own+`"}`)
	if n := len(api.store.attempts); n != 0 {
		t.Fatalf("%d right codes count as wrong", n)
	}
	// For someone who is not a clinician, a clinician's code does not exist.
	clinicianCode := invite(manuel, `{"invite_type":"health_professional"}`)
	expectCode(t, ana, 404, "invite_not_found", "POST", "/v1/care-invites/accept", `{"code":"`+clinicianCode+`"}`)
	if n := len(api.store.attempts); n != 1 {
		t.Fatalf("%d wrong codes, want 1", n)
	}
	assignment := rita.must(200, "POST", "/v1/care-invites/accept", `{"code":"`+clinicianCode+`"}`)["assignment_id"].(string)
	api.pushes.waitPush(t, manuelAcc.ID, service.CareEventClinicianJoined)

	// 10 wrong codes in an hour block even a good one, also when they are sent
	// at the same time.
	if got := atOnce(15, func() int {
		status, _ := joana.call("POST", "/v1/care-invites/accept", `{"code":"ZZZZ2222"}`)
		return status
	}); !slices.Equal(got, slices.Concat(slices.Repeat([]int{404}, 10), slices.Repeat([]int{429}, 5))) {
		t.Fatalf("15 wrong codes at once: %v", got)
	}
	good := invite(manuel, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)
	expectCode(t, joana, 429, "rate_limited", "POST", "/v1/care-invites/accept", `{"code":"`+good+`"}`)
	expectCode(t, joana, 400, "validation_failed", "POST", "/v1/care-invites/accept", `{"code":"  "}`)

	// The care team: the patient changes the level, and the caregiver is told.
	team := manuel.must(200, "GET", "/v1/me/care-team", "")
	caregivers, clinicians := team["caregivers"].([]any), team["clinicians"].([]any)
	if len(caregivers) != 1 || field(caregivers[0], "relationship") != "Filha" || len(clinicians) != 1 {
		t.Fatalf("team: %v", team)
	}
	link := accepted["link_id"].(string)
	expectCode(t, manuel, 400, "invalid_request", "PATCH", "/v1/me/caregivers/"+link, `{}`)
	expectCode(t, manuel, 400, "validation_failed", "PATCH", "/v1/me/caregivers/"+link, `{"permission_level":"everything"}`)
	if l := manuel.must(200, "PATCH", "/v1/me/caregivers/"+link, `{"permission_level":"full_access"}`); l["permission_level"] != "full_access" {
		t.Fatalf("level: %v", l)
	}
	api.pushes.waitPush(t, anaAcc.ID, service.CareEventPermissionChanged)
	expectCode(t, joana, 404, "not_found", "PATCH", "/v1/me/caregivers/"+link, `{"permission_level":"alerts_only"}`)
	manuel.must(200, "PATCH", "/v1/me/caregivers/"+link, `{"permission_level":"full_access","relationship":"Filha mais nova"}`)
	if n := audited(domain.AuditCaregiverLevelChanged, manuelAcc); n != 1 {
		t.Fatalf("the new level is recorded %d times", n)
	}

	// Revoking ends the access at once; revoking again changes nothing.
	dashboard := "/v1/patients/" + manuelAcc.PatientID.String() + "/dashboard"
	ana.must(200, "GET", dashboard, "")
	manuel.must(204, "POST", "/v1/me/caregivers/"+link+"/revoke", `{"reason":" Já não preciso "}`)
	api.pushes.waitPush(t, anaAcc.ID, service.CareEventCaregiverRevoked)
	manuel.must(204, "POST", "/v1/me/caregivers/"+link+"/revoke", "")
	if n := audited(domain.AuditCaregiverRevoked, manuelAcc); n != 1 {
		t.Fatalf("the revoke is recorded %d times", n)
	}
	expectCode(t, ana, 404, "not_found", "GET", dashboard, "")

	// A caregiver leaves; the patient is told.
	brunoLink := accept(bruno, manuel, `{"invite_type":"caregiver","permission_level":"alerts_and_values"}`)["link_id"].(string)
	bruno.must(204, "DELETE", "/v1/caregiving/"+brunoLink, "")
	api.pushes.waitPush(t, manuelAcc.ID, service.CareEventCaregiverLeft)
	expectCode(t, bruno, 404, "not_found", "DELETE", "/v1/caregiving/"+brunoLink, "")
	if n := audited(domain.AuditCaregiverRevoked, brunoAcc); n != 1 {
		t.Fatalf("leaving is recorded %d times", n)
	}

	// The clinician ends the follow-up: the patient is told and the access ends.
	record := "/v1/patients/" + manuelAcc.PatientID.String() + "/clinical-record"
	rita.must(200, "GET", record, "")
	expectCode(t, ana, 404, "not_found", "POST", "/v1/assignments/"+assignment+"/end", "")
	rita.must(204, "POST", "/v1/assignments/"+assignment+"/end", "")
	api.pushes.waitPush(t, manuelAcc.ID, service.CareEventFollowUpEnded)
	expectCode(t, rita, 404, "not_found", "GET", record, "")
	if n := audited(domain.AuditFollowUpEnded, ritaAcc); n != 1 {
		t.Fatalf("the end of the follow-up is recorded %d times", n)
	}
}

func TestMemoryFollowedPatients(t *testing.T) {
	api := newMemAPI(t)
	manuel, manuelAcc := api.user(t, "Manuel Sousa", true)
	rosa, rosaAcc := api.user(t, "Rosa Gonçalves", true)
	ana, anaAcc := api.user(t, "Ana Sousa", false)
	bruno, brunoAcc := api.user(t, "Bruno Reis", false)
	rita, ritaAcc := api.user(t, "Rita Matos", false, domain.RoleHealthProfessional)
	stranger, _ := api.user(t, "Joana Reis", true)
	accept(ana, manuel, `{"invite_type":"caregiver","permission_level":"alerts_only"}`)
	accept(ana, rosa, `{"invite_type":"caregiver","permission_level":"full_access"}`)
	accept(bruno, rosa, `{"invite_type":"caregiver","permission_level":"alerts_and_values"}`)
	accept(rita, rosa, `{"invite_type":"health_professional"}`)
	manuelID, rosaID := manuelAcc.PatientID.String(), rosaAcc.PatientID.String()
	patient := func(id, view string) string { return "/v1/patients/" + id + "/" + view }

	// The list: values only for the levels that have them.
	byName := map[string]any{}
	for _, p := range items(ana.must(200, "GET", "/v1/caregiving/patients", "")) {
		byName[field(p, "full_name").(string)] = p
	}
	m, r := byName["Manuel Sousa"], byName["Rosa Gonçalves"]
	if field(m, "permission_level") != "alerts_only" || field(m, "latest_glucose") != nil || field(m, "recent_series") != nil {
		t.Fatalf("alerts_only sees values: %v", m)
	}
	if field(field(r, "latest_glucose"), "value_mg_dl") != 48.0 || field(field(r, "latest_glucose"), "range_status") != "critical_low" ||
		len(field(r, "recent_series").([]any)) != 1 {
		t.Fatalf("full_access: %v", r)
	}
	// Only the values are a recorded read.
	if manuels, rosas := api.store.audited(domain.AuditRealtimeGlucoseView, *manuelAcc.PatientID, anaAcc.ID),
		api.store.audited(domain.AuditRealtimeGlucoseView, *rosaAcc.PatientID, anaAcc.ID); manuels != 0 || rosas != 1 {
		t.Fatalf("the list recorded %d views of manuel and %d of rosa", manuels, rosas)
	}

	// The dashboard: alerts_only gets the alerts without the value.
	d := ana.must(200, "GET", patient(manuelID, "dashboard"), "")
	alert := d["alerts"].([]any)[0]
	if d["limits"] != nil || d["glucose_series"] != nil || d["latest_glucose"] != nil || d["latest_prediction"] != nil || d["meals"] != nil ||
		field(alert, "source_value_mg_dl") != nil || strings.Contains(field(alert, "message").(string), "48") {
		t.Fatalf("alerts_only dashboard: %v", d)
	}
	// alerts_and_values adds the values, and full_access the diary.
	d = bruno.must(200, "GET", patient(rosaID, "dashboard"), "")
	if field(d["limits"], "critical_low_mg_dl") != 55.0 || len(field(d["glucose_series"], "items").([]any)) != 1 ||
		field(d["latest_glucose"], "value_mg_dl") != 48.0 || d["latest_heart_rate"] != nil || d["meals"] != nil ||
		field(d["latest_prediction"], "predicted_mg_dl") != 44.0 || field(d["latest_prediction"], "predicted_risk") != "imminent_hypoglycemia" ||
		field(d["alerts"].([]any)[0], "source_value_mg_dl") != 48.0 {
		t.Fatalf("alerts_and_values dashboard: %v", d)
	}
	// An old forecast is not shown as the current one.
	api.store.forecastIsFrom(domain.PredictionFreshFor + time.Minute)
	if d = bruno.must(200, "GET", patient(rosaID, "dashboard"), ""); d["latest_prediction"] != nil || d["latest_glucose"] == nil {
		t.Fatalf("a forecast that is too old: %v", d)
	}
	d = ana.must(200, "GET", patient(rosaID, "dashboard"), "")
	if meals, ok := d["meals"].([]any); !ok || len(meals) != 0 || d["insulin_logs"] == nil || d["activities"] == nil {
		t.Fatalf("full_access dashboard: %v", d)
	}
	expectCode(t, ana, 400, "validation_failed", "GET", patient(rosaID, "dashboard")+"?from=2026-11-01T00:00:00Z&to=2026-12-01T00:00:00Z", "")

	// The clinician: the list, the record and the notes, not the dashboard.
	if l := items(rita.must(200, "GET", "/v1/professional/patients", "")); len(l) != 1 || field(l[0], "full_name") != "Rosa Gonçalves" {
		t.Fatalf("clinician list: %v", l)
	}
	expectCode(t, ana, 403, "forbidden", "GET", "/v1/professional/patients", "")
	rec := rita.must(200, "GET", patient(rosaID, "clinical-record"), "")
	if rec["full_name"] != "Rosa Gonçalves" || rec["stats"] == nil || rec["profile"] == nil || rec["assignment_id"] == nil ||
		len(field(rec["glucose_series"], "items").([]any)) != 1 || rec["latest_report"] != nil {
		t.Fatalf("record: %v", rec)
	}
	expectCode(t, rita, 404, "not_found", "GET", patient(rosaID, "dashboard"), "")
	expectCode(t, ana, 404, "not_found", "GET", patient(rosaID, "clinical-record"), "")
	expectCode(t, rita, 400, "validation_failed", "PATCH", patient(rosaID, "clinical-notes"), `{}`)
	notes := rita.must(200, "PATCH", patient(rosaID, "clinical-notes"), `{"clinical_notes":"  Ajustar a basal.\nRever em 2 semanas.  "}`)
	if notes["clinical_notes"] != "Ajustar a basal.\nRever em 2 semanas." {
		t.Fatalf("notes: %v", notes)
	}
	if rita.must(200, "PATCH", patient(rosaID, "clinical-notes"), `{"clinical_notes":"   "}`)["clinical_notes"] != nil {
		t.Fatal("blank notes clear them")
	}
	expectCode(t, ana, 404, "not_found", "PATCH", patient(rosaID, "clinical-notes"), `{"clinical_notes":"x"}`)

	// Alerts: every caregiver and the clinician. Reports: full_access and the clinician.
	if a := items(ana.must(200, "GET", patient(manuelID, "alerts"), "")); field(a[0], "source_value_mg_dl") != nil ||
		strings.Contains(field(a[0], "message").(string), "48") {
		t.Fatalf("alerts_only alerts: %v", a)
	}
	if a := items(rita.must(200, "GET", patient(rosaID, "alerts"), "")); field(a[0], "source_value_mg_dl") != 48.0 {
		t.Fatalf("clinician alerts: %v", a)
	}
	// The caregiver's list has the alerts of every patient, each one as its level
	// allows. The clinician follows no one as a caregiver.
	all := items(ana.must(200, "GET", "/v1/caregiving/alerts", ""))
	if len(all) != 2 {
		t.Fatalf("alerts of all the patients: %v", all)
	}
	for _, a := range all {
		value, hidden := field(field(a, "alert"), "source_value_mg_dl"), field(a, "patient_id") == manuelID
		if hidden != (value == nil) || hidden == strings.Contains(field(field(a, "alert"), "message").(string), "48") ||
			field(a, "patient_full_name") != map[bool]string{true: "Manuel Sousa", false: "Rosa Gonçalves"}[hidden] {
			t.Fatalf("alert of a followed patient: %v", a)
		}
	}
	if a := items(rita.must(200, "GET", "/v1/caregiving/alerts", "")); len(a) != 0 {
		t.Fatalf("rita has a list of alerts: %v", a)
	}
	expectCode(t, ana, 400, "validation_failed", "GET", "/v1/caregiving/alerts?severity=loud", "")
	expectCode(t, bruno, 404, "not_found", "GET", patient(rosaID, "reports"), "")
	ana.must(200, "GET", patient(rosaID, "reports"), "")
	rita.must(200, "GET", patient(rosaID, "reports"), "")

	// Someone with no access gets 404, as for a patient that does not exist.
	expectCode(t, stranger, 404, "not_found", "GET", patient(rosaID, "dashboard"), "")
	expectCode(t, ana, 404, "not_found", "GET", patient(uuid.NewString(), "dashboard"), "")

	// What the audit log has: repeated reads are one row, each change has its own.
	rosaPID, manuelPID := *rosaAcc.PatientID, *manuelAcc.PatientID
	for _, c := range []struct {
		operation      string
		patient, actor uuid.UUID
		want           int
	}{
		{domain.AuditRealtimeGlucoseView, manuelPID, anaAcc.ID, 1}, // the dashboard and the alerts
		{domain.AuditRealtimeGlucoseView, rosaPID, anaAcc.ID, 1},   // the lists and the dashboard
		{domain.AuditFoodDiaryView, rosaPID, anaAcc.ID, 1},
		{domain.AuditFoodDiaryView, rosaPID, brunoAcc.ID, 0},
		{domain.AuditRealtimeGlucoseView, rosaPID, brunoAcc.ID, 1},
		{domain.AuditRealtimeGlucoseView, rosaPID, ritaAcc.ID, 1}, // the list, the record and the alerts
		{domain.AuditFoodDiaryView, rosaPID, ritaAcc.ID, 1},
		{domain.AuditClinicalNotesChange, rosaPID, ritaAcc.ID, 2},
		{domain.AuditReportView, rosaPID, anaAcc.ID, 1},
		{domain.AuditReportView, rosaPID, ritaAcc.ID, 1},
		{domain.AuditReportView, rosaPID, brunoAcc.ID, 0},
	} {
		if n := api.store.audited(c.operation, c.patient, c.actor); n != c.want {
			t.Errorf("%s of %s by %s: %d rows, want %d", c.operation, c.patient, c.actor, n, c.want)
		}
	}
}

func TestMemoryReportsOfFollowedPatients(t *testing.T) {
	api := newMemAPI(t)
	rosa, rosaAcc := api.user(t, "Rosa Gonçalves", true)
	ana, _ := api.user(t, "Ana Sousa", false)
	rita, ritaAcc := api.user(t, "Rita Matos", false, domain.RoleHealthProfessional)
	accept(ana, rosa, `{"invite_type":"caregiver","permission_level":"full_access"}`)
	accept(rita, rosa, `{"invite_type":"health_professional"}`)
	path := "/v1/patients/" + rosaAcc.PatientID.String() + "/reports"
	today := domain.LisbonDate(time.Now()).Format(time.DateOnly)
	period := `{"period_type":"day","start_date":"` + today + `","end_date":"` + today + `"}`

	// The clinician generates reports, and each one is a recorded read of the
	// patient's data.
	expectCode(t, ana, 404, "not_found", "POST", path, period)
	recorded := func() int { return api.store.audited(domain.AuditReportView, *rosaAcc.PatientID, ritaAcc.ID) }
	if r := rita.must(201, "POST", path, period); r["generated_by_role"] != "professional" || recorded() != 1 {
		t.Fatalf("report %v, recorded %d times", r, recorded())
	}

	// Without a date, the answer names the field.
	for _, url := range []string{path, "/v1/me/reports"} {
		c := map[string]*client{path: rita, "/v1/me/reports": rosa}[url]
		for body, want := range map[string]string{
			`{"period_type":"week"}`:                              "start_date,end_date",
			`{"period_type":"week","end_date":"` + today + `"}`:   "start_date",
			`{"period_type":"week","start_date":"` + today + `"}`: "end_date",
		} {
			var fields []string
			for _, d := range c.must(400, "POST", url, body)["details"].([]any) {
				fields = append(fields, field(d, "field").(string))
			}
			if got := strings.Join(fields, ","); got != want {
				t.Errorf("POST %s %s: %s, want %s", url, body, got, want)
			}
		}
	}

	// The patient and the clinician share the 20 reports of a day.
	for range 10 {
		rosa.must(201, "POST", "/v1/me/reports", period)
	}
	for range 9 {
		rita.must(201, "POST", path, period)
	}
	expectCode(t, rita, 429, "rate_limited", "POST", path, period)
	expectCode(t, rosa, 429, "rate_limited", "POST", "/v1/me/reports", period)
}

func TestMemoryEmergencyContacts(t *testing.T) {
	api := newMemAPI(t)
	manuel, manuelAcc := api.user(t, "Manuel Sousa", true)
	ana, anaAcc := api.user(t, "Ana Sousa", false)
	bruno, _ := api.user(t, "Bruno Reis", false)
	const path = "/v1/me/emergency-contacts"

	// Phones are kept in international format, and texts are on by default.
	first := manuel.must(201, "POST", path, `{"full_name":" Joana Sousa ","phone":"+351 913-456-789"}`)
	if first["phone"] != "+351913456789" || first["full_name"] != "Joana Sousa" || first["notify_by_sms"] != true ||
		first["call_priority"] != 1.0 || first["relationship"] != nil {
		t.Fatalf("contact: %v", first)
	}
	for _, body := range []string{
		`{"full_name":"Rui","phone":"912345678"}`,
		`{"full_name":" ","phone":"+351912345678"}`,
		`{"phone":"+351912345678"}`,
		`{"full_name":"Rui","phone":"+351912345678","relationship":"` + strings.Repeat("x", 51) + `"}`,
	} {
		expectCode(t, manuel, 400, "validation_failed", "POST", path, body)
	}
	second := manuel.must(201, "POST", path, `{"full_name":"Pedro Sousa","relationship":"Filho","phone":"+351926789012","notify_by_sms":false}`)
	if second["call_priority"] != 2.0 || second["relationship"] != "Filho" {
		t.Fatalf("second: %v", second)
	}

	// Texts turned on send the notice; other changes do not.
	expectCode(t, manuel, 400, "invalid_request", "PATCH", path+"/"+id(second), `{}`)
	expectCode(t, manuel, 400, "validation_failed", "PATCH", path+"/"+id(second), `{"phone":"123"}`)
	manuel.must(200, "PATCH", path+"/"+id(second), `{"notify_by_sms":true}`)
	if c := manuel.must(200, "PATCH", path+"/"+id(first), `{"relationship":"Mulher"}`); c["relationship"] != "Mulher" {
		t.Fatalf("relationship: %v", c)
	}
	if c := manuel.must(200, "PATCH", path+"/"+id(first), `{"relationship":null}`); c["relationship"] != nil {
		t.Fatalf("relationship cleared: %v", c)
	}
	notices := func() []string { return api.store.notices[*manuelAcc.PatientID] }
	if !slices.Equal(notices(), []string{"+351913456789", "+351926789012"}) {
		t.Fatalf("notices to %v", notices())
	}

	// Each number is in the list once.
	expectCode(t, manuel, 409, "contact_exists", "POST", path, `{"full_name":"Joana","phone":"+351 913 456 789"}`)
	expectCode(t, manuel, 409, "contact_exists", "PATCH", path+"/"+id(second), `{"phone":"+351913456789"}`)

	// A new order has every contact, once.
	order := func(ids ...string) string { return `{"contact_ids":["` + strings.Join(ids, `","`) + `"]}` }
	expectCode(t, manuel, 400, "validation_failed", "PUT", path+"/order", order(id(first), id(first)))
	expectCode(t, manuel, 409, "list_outdated", "PUT", path+"/order", order(id(first)))
	reordered := items(manuel.must(200, "PUT", path+"/order", order(id(second), id(first))))
	if id(reordered[0].(map[string]any)) != id(second) || field(reordered[1], "call_priority") != 2.0 {
		t.Fatalf("reordered: %v", reordered)
	}

	// Removing one moves the others up; at most 10.
	manuel.must(204, "DELETE", path+"/"+id(second), "")
	if l := items(manuel.must(200, "GET", path, "")); len(l) != 1 || field(l[0], "call_priority") != 1.0 {
		t.Fatalf("after removing: %v", l)
	}
	for i := 2; i <= 10; i++ {
		manuel.must(201, "POST", path, fmt.Sprintf(`{"full_name":"Contacto %d","phone":"+3519100000%02d"}`, i, i))
	}
	expectCode(t, manuel, 409, "contact_limit_reached", "POST", path, `{"full_name":"Onze","phone":"+351910000011"}`)

	// At most 5 notices a day, and one to each number: the contact is saved
	// all the same.
	if want := []string{"+351913456789", "+351926789012", "+351910000002", "+351910000003", "+351910000004"}; !slices.Equal(notices(), want) {
		t.Fatalf("notices to %v, want %v", notices(), want)
	}

	// Only caregivers with full_access read them, and the read is recorded.
	accept(ana, manuel, `{"invite_type":"caregiver","permission_level":"full_access"}`)
	accept(bruno, manuel, `{"invite_type":"caregiver","permission_level":"alerts_and_values"}`)
	patientPath := "/v1/patients/" + manuelAcc.PatientID.String() + "/emergency-contacts"
	if l := items(ana.must(200, "GET", patientPath, "")); len(l) != 10 {
		t.Fatalf("ana reads %d contacts", len(l))
	}
	if n := api.store.audited(domain.AuditEmergencyContactView, *manuelAcc.PatientID, anaAcc.ID); n != 1 {
		t.Fatalf("the read is recorded %d times", n)
	}
	expectCode(t, bruno, 404, "not_found", "GET", patientPath, "")
	expectCode(t, ana, 404, "patient_profile_not_found", "POST", path, `{"full_name":"X","phone":"+351912345678"}`)
}

func TestMemoryCompanyLicense(t *testing.T) {
	api := newMemAPI(t)
	manuel, _ := api.user(t, "Manuel Sousa", true)
	joana, _ := api.user(t, "Joana Reis", true)
	ana, _ := api.user(t, "Ana Sousa", false)
	api.store.codes = map[string]string{"ATLANTICO-7F3K9Q": "available", "ATLANTICO-2W6N8R": "available",
		"ATLANTICO-OLD": "expired", "ATLANTICO-REVOKE": "revoked"}
	const path = "/v1/me/license"

	if l := manuel.must(200, "GET", path, ""); l["source"] != "free" || l["plan_label"] != "Plano Gratuito" ||
		l["company"] != nil || l["subscription"] != nil {
		t.Fatalf("free: %v", l)
	}
	expectCode(t, manuel, 400, "validation_failed", "POST", path, `{"code":"  "}`)
	expectCode(t, manuel, 404, "code_not_found", "POST", path, `{"code":"ATLANTICO-XXXXXX"}`)
	expectCode(t, manuel, 404, "code_not_found", "POST", path, `{"code":"atlantico-revoke"}`)
	expectCode(t, manuel, 409, "code_unavailable", "POST", path, `{"code":"ATLANTICO-OLD"}`)

	// Case and spaces do not matter.
	l := manuel.must(200, "POST", path, `{"code":" atlantico-7f3k9q "}`)
	if l["source"] != "company" || l["plan_label"] != "Plano Empresarial" || field(l["company"], "active") != true ||
		field(l["company"], "company_name") != "Transportes Atlântico, S.A." || l["subscription"] != nil {
		t.Fatalf("licence: %v", l)
	}
	if _, err := time.Parse("2006-01-02", field(l["company"], "contract_end_date").(string)); err != nil {
		t.Fatalf("contract end: %v", err)
	}
	expectCode(t, manuel, 409, "already_licensed", "POST", path, `{"code":"ATLANTICO-2W6N8R"}`)

	// Unusable codes count as wrong: 10 in an hour block even a good one.
	expectCode(t, joana, 409, "code_unavailable", "POST", path, `{"code":"ATLANTICO-7F3K9Q"}`)
	for i := range 9 {
		expectCode(t, joana, 404, "code_not_found", "POST", path, fmt.Sprintf(`{"code":"WRONG-%d"}`, i))
	}
	expectCode(t, joana, 429, "rate_limited", "POST", path, `{"code":"ATLANTICO-2W6N8R"}`)
	expectCode(t, ana, 404, "patient_profile_not_found", "GET", path, "")
}
