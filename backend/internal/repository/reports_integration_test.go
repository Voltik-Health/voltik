package repository_test

import (
	"errors"
	"testing"
	"time"

	"github.com/voltik/voltik/backend/internal/domain"
)

// A PDF made before the summary arrived is never the one that is kept.
func TestReportPDFMadeBeforeTheSummary(t *testing.T) {
	s := newStore(t)
	p := createPatient(t, s, createAccount(t, s, "google", "manuel", nil).ID)
	day := domain.LisbonDate(time.Now()).AddDate(0, 0, -1)
	from := domain.DayStart(day)
	stats := domain.ComputeStats([]domain.Point{{At: from, Value: 120}, {At: from.Add(5 * time.Minute), Value: 130}},
		from, from.AddDate(0, 0, 1), domain.DefaultThresholds, 0)
	old, err := s.CreateReport(ctx, domain.ReportFromStats(stats, p.ID, "day", day, day, domain.GeneratedByPatient))
	if err != nil {
		t.Fatal(err)
	}
	if err := s.SetReportSummary(ctx, p.ID, old.ID, ptr("Correu bem."), nil); err != nil {
		t.Fatal(err)
	}
	pdf := domain.StoredFile{Purpose: domain.FileReportPDF, ContentType: "application/pdf", Data: []byte("%PDF")}
	if _, err := s.SetReportPDF(ctx, old, pdf); !errors.Is(err, domain.ErrReportChanged) {
		t.Fatalf("old PDF: %v", err)
	}
	now, err := s.GetReport(ctx, p.ID, old.ID)
	if err != nil {
		t.Fatal(err)
	}
	if _, err := s.SetReportPDF(ctx, now, pdf); err != nil {
		t.Fatal(err)
	}
}
