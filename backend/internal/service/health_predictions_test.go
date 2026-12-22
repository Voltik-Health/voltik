package service

import (
	"context"
	"errors"
	"io"
	"log/slog"
	"testing"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
)

type countingTrigger struct{ calls int }

func (c *countingTrigger) ReadingsArrived(context.Context, uuid.UUID) { c.calls++ }

// noCardStore answers only PatientCard, with an error: enough for afterReadings.
type noCardStore struct{ HealthStore }

func (noCardStore) PatientCard(context.Context, uuid.UUID) (domain.PatientCard, error) {
	return domain.PatientCard{}, errors.New("offline")
}

func TestOnlySensorReadingsAskForAForecast(t *testing.T) {
	trigger := &countingTrigger{}
	h := NewHealth(noCardStore{}, nil, trigger, slog.New(slog.NewTextHandler(io.Discard, nil)))

	h.afterReadings(context.Background(), uuid.New(), []domain.GlucoseReading{{Source: domain.SourceManual}})
	if trigger.calls != 0 {
		t.Fatal("a fingerstick must not ask for a forecast")
	}
	h.afterReadings(context.Background(), uuid.New(), []domain.GlucoseReading{{Source: domain.SourceManual}, {Source: domain.SourceCGM}})
	if trigger.calls != 1 {
		t.Fatalf("calls = %d, want one forecast for a batch with a sensor reading", trigger.calls)
	}
}
