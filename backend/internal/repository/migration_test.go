package repository_test

import (
	"testing"
	"time"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
)

// The newest migration can be undone and applied again on a database that is
// in use. The rows below are the ones that the care team migration touches.
func TestNewestMigrationDownAndUp(t *testing.T) {
	s := newStore(t)
	ana := createAccount(t, s, "microsoft", "ana", nil)
	p := createPatient(t, s, createAccount(t, s, "google", "manuel", nil).ID)
	invite, err := s.CreateCareInvite(ctx, p.ID, domain.NewCareInvite{Type: domain.InviteCaregiver,
		PermissionLevel: ptr("full_access"), Relationship: ptr("Filha")}, "ABCDEFGH", time.Now().Add(domain.InviteValidity))
	if err != nil {
		t.Fatal(err)
	}
	if _, err := s.AcceptCareInvite(ctx, ana.ID, invite.Code, time.Now()); err != nil {
		t.Fatal(err)
	}
	if _, err := s.ReserveCodeAttempt(ctx, ana.ID, domain.CodeKindCareInvite, time.Now()); err != nil {
		t.Fatal(err)
	}
	// A text of each kind: the notice to the contact and one of an alert.
	if _, err := s.CreateEmergencyContact(ctx, domain.EmergencyContact{PatientID: p.ID, FullName: "Joana", Phone: "+351913456789",
		NotifyBySMS: true}); err != nil {
		t.Fatal(err)
	}
	dbtest.Exec(t, `INSERT INTO devices (patient_id, device_type_id, brand_model)
		SELECT $1, id, 'Voltik CGM simulator' FROM device_types WHERE code = 'cgm_sensor'`, p.ID)
	dbtest.Exec(t, `INSERT INTO alerts (device_id, alert_type, severity, title, message)
		SELECT id, 'sensor_disconnected', 'warning', 'Sensor sem sinal', 'O sensor deixou de enviar dados.' FROM devices`)
	dbtest.Exec(t, `INSERT INTO sms_messages (alert_id, escalation_step, phone, body)
		SELECT id, 1, '+351913456789', 'O sensor deixou de enviar dados.' FROM alerts`)

	dbtest.DownAndUp(t)

	for sql, want := range map[string]int{
		// What was there before the migration stays.
		`SELECT count(*) FROM care_invites WHERE used_at IS NOT NULL`:                           1,
		`SELECT count(*) FROM caregiver_links WHERE status = 'active'`:                          1,
		`SELECT count(*) FROM emergency_contacts`:                                               1,
		`SELECT count(*) FROM sms_messages WHERE purpose = 'escalation' AND patient_id IS NULL`: 1,
		// What only the migration has is gone.
		`SELECT count(*) FROM caregiver_links WHERE relationship IS NOT NULL`: 0,
		`SELECT count(*) FROM sms_messages WHERE purpose = 'contact_notice'`:  0,
		`SELECT count(*) FROM failed_code_attempts`:                           0,
	} {
		if got := dbtest.Count(t, sql); got != want {
			t.Errorf("%s = %d, want %d", sql, got, want)
		}
	}
	// The API can still use the tables that were created again.
	if _, err := s.ReserveCodeAttempt(ctx, ana.ID, domain.CodeKindCareInvite, time.Now()); err != nil {
		t.Fatal(err)
	}
}
