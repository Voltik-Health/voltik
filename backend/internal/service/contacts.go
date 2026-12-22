package service

import (
	"context"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

// --- Emergency contacts (UC050–UC054) -------------------------------------------
// A new contact, a new number or texts turned on queue a notice to the
// contact, which the SMS outbox sends within 30 seconds.

func (c *Care) ListContacts(ctx context.Context, a domain.Account) ([]domain.EmergencyContact, error) {
	pid, err := patientOf(a)
	if err != nil {
		return nil, err
	}
	return c.store.ListEmergencyContacts(ctx, pid)
}

func (c *Care) CreateContact(ctx context.Context, a domain.Account, n domain.EmergencyContact) (domain.EmergencyContact, error) {
	pid, err := patientOf(a)
	if err != nil {
		return n, err
	}
	n.PatientID = pid
	n.Normalize()
	if err := n.Validate(); err != nil {
		return n, err
	}
	return c.store.CreateEmergencyContact(ctx, n)
}

func (c *Care) UpdateContact(ctx context.Context, a domain.Account, contactID uuid.UUID, ch domain.EmergencyContactChange) (domain.EmergencyContact, error) {
	pid, err := patientOf(a)
	if err != nil {
		return domain.EmergencyContact{}, err
	}
	return c.store.UpdateEmergencyContact(ctx, pid, contactID, ch.Apply)
}

func (c *Care) DeleteContact(ctx context.Context, a domain.Account, contactID uuid.UUID) error {
	pid, err := patientOf(a)
	if err != nil {
		return err
	}
	return c.store.DeleteEmergencyContact(ctx, pid, contactID)
}

func (c *Care) ReorderContacts(ctx context.Context, a domain.Account, ids []uuid.UUID) ([]domain.EmergencyContact, error) {
	pid, err := patientOf(a)
	if err != nil {
		return nil, err
	}
	if err := domain.CheckContactOrder(ids); err != nil {
		return nil, err
	}
	return c.store.ReorderEmergencyContacts(ctx, pid, ids)
}

// PatientContacts are a followed patient's emergency contacts, read-only, for
// caregivers with full_access; the audit log records emergency_contacts_view.
func (c *Care) PatientContacts(ctx context.Context, a domain.Account, patientID uuid.UUID, meta domain.RequestMeta) ([]domain.EmergencyContact, error) {
	if _, err := c.store.OpenPatient(ctx, a.ID, patientID, domain.ViewEmergencyContacts, meta); err != nil {
		return nil, err
	}
	return c.store.ListEmergencyContacts(ctx, patientID)
}
