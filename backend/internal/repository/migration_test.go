package repository_test

import (
	"testing"
	"time"

	"github.com/voltik/voltik/backend/internal/database/dbtest"
	"github.com/voltik/voltik/backend/internal/domain"
)

// The newest migration can be undone and applied again on a database that is
// in use. The rows below are the ones of a Dexcom account (000009).
func TestNewestMigrationDownAndUp(t *testing.T) {
	s := newStore(t)
	p := createPatient(t, s, createAccount(t, s, "google", "manuel", nil).ID)
	now := time.Now()
	connect := func(replace bool) domain.Device {
		t.Helper()
		d, err := s.ConnectAccount(ctx, p.ID, domain.ProviderDexcom, domain.DexcomBrandModel,
			domain.SealedTokens{Access: []byte("a"), Refresh: []byte("r"), ExpiresAt: now.Add(time.Hour)}, replace)
		if err != nil || d.ConnectedAccount == nil {
			t.Fatalf("connect = %+v %v", d, err)
		}
		return d
	}
	first := connect(false)

	dbtest.DownAndUp(t)

	// The sensor stays, without the account that only the migration has.
	devices, err := s.ListDevices(ctx, p.ID)
	if err != nil || len(devices) != 1 || devices[0].ID != first.ID || devices[0].ConnectedAccount != nil {
		t.Fatalf("devices = %+v %v", devices, err)
	}
	// The API can still use the table that was created again.
	connect(true)
	if _, err := s.ClaimConnection(ctx, domain.ProviderDexcom, time.Now().Add(time.Second), now.Add(time.Hour)); err != nil {
		t.Fatalf("claim = %v", err)
	}
}
