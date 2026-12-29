package simulator

import (
	"context"
	"io"
	"log/slog"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

// memory is the database of the simulator: the sensors in use and the readings of each patient.
type memory struct {
	devices  []domain.Device
	readings map[uuid.UUID][]domain.ReadingInput
}

func (m *memory) SimulatorDevices(context.Context) ([]domain.Device, error) { return m.devices, nil }

func (m *memory) CGMSlots(_ context.Context, patientID uuid.UUID, from, to time.Time) (map[int64]bool, error) {
	slots := map[int64]bool{}
	for _, r := range m.readings[patientID] {
		if !r.MeasuredAt.Before(from) && r.MeasuredAt.Before(to) {
			slots[r.MeasuredAt.Unix()/300] = true
		}
	}
	return slots, nil
}

func (m *memory) IngestSimulated(_ context.Context, patientID uuid.UUID, in []domain.ReadingInput) error {
	m.readings[patientID] = append(m.readings[patientID], in...)
	return nil
}

func TestASensorInThePlaceOfAnotherGoesOnWhereItStopped(t *testing.T) {
	traces, err := LoadTraces()
	if err != nil {
		t.Fatal(err)
	}
	manuel, maria := uuid.New(), uuid.New()
	first, second := domain.Device{ID: uuid.New(), PatientID: manuel}, domain.Device{ID: uuid.New(), PatientID: manuel}
	db := &memory{devices: []domain.Device{first}, readings: map[uuid.UUID][]domain.ReadingInput{}}
	sim := New(db, db, traces, slog.New(slog.NewTextHandler(io.Discard, nil)))
	now := time.Date(2026, 12, 29, 10, 2, 0, 0, time.UTC)
	sim.now = func() time.Time { return now }

	sim.Tick(context.Background())
	month := len(db.readings[manuel])
	if month != 30*288+1 {
		t.Fatalf("the first sensor wrote %d readings, want one per 5 minutes for 30 days", month)
	}

	// Ten minutes later there is another sensor, and another patient.
	now = now.Add(10 * time.Minute)
	db.devices = []domain.Device{second, {ID: uuid.New(), PatientID: maria}}
	sim.Tick(context.Background())
	added := db.readings[manuel][month:]
	if len(added) != 2 || *added[0].DeviceID != second.ID || !added[0].MeasuredAt.Equal(time.Date(2026, 12, 29, 10, 5, 0, 0, time.UTC)) {
		t.Fatalf("the second sensor wrote %d readings, want the 2 since the first one stopped: %+v", len(added), added[:min(2, len(added))])
	}
	if n := len(db.readings[maria]); n != 30*288+1 {
		t.Fatalf("the other patient has %d readings, want 30 days", n)
	}
}

func TestAnExpiredSensorWritesNothing(t *testing.T) {
	traces, err := LoadTraces()
	if err != nil {
		t.Fatal(err)
	}
	now := time.Date(2026, 12, 29, 10, 0, 0, 0, time.UTC)
	yesterday := now.Add(-24 * time.Hour)
	manuel := uuid.New()
	db := &memory{devices: []domain.Device{{ID: uuid.New(), PatientID: manuel, SensorExpiresAt: &yesterday}}, readings: map[uuid.UUID][]domain.ReadingInput{}}
	sim := New(db, db, traces, slog.New(slog.NewTextHandler(io.Discard, nil)))
	sim.now = func() time.Time { return now }
	sim.Tick(context.Background())
	if n := len(db.readings[manuel]); n != 0 {
		t.Fatalf("an expired sensor wrote %d readings", n)
	}
}
