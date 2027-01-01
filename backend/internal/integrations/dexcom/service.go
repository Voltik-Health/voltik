package dexcom

import (
	"context"
	"encoding/base64"
	"errors"
	"fmt"
	"log/slog"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/encryption"
)

const (
	// SyncEvery is how often each account is asked for new readings (UC082).
	SyncEvery = 15 * time.Minute

	// A phone without internet sends its readings to Dexcom later, out of order:
	// each sync asks again for the last day, and the first of each day for the
	// last 30. A reading already stored is not stored twice.
	overlap = 24 * time.Hour
	// The access token is renewed a little before it expires.
	renewBefore = 2 * time.Minute
	// One account must finish well before another instance could take it.
	syncTimeout  = 10 * time.Minute
	renewTimeout = time.Minute
	saveAgain    = 2 * time.Second

	maxCodeLength = 4096 // sealed
)

// Store is what the integration needs from the database (internal/repository).
type Store interface {
	ListDevices(ctx context.Context, patientID uuid.UUID) ([]domain.Device, error)
	ConnectAccount(ctx context.Context, patientID uuid.UUID, provider, brandModel string, t domain.SealedTokens, replace bool) (domain.Device, error)
	ClaimConnection(ctx context.Context, provider string, now, next time.Time) (domain.AccountConnection, error)
	RenewTokens(ctx context.Context, connectionID uuid.UUID, old, renewed domain.SealedTokens) (bool, error)
	LoseAuthorisation(ctx context.Context, c domain.AccountConnection, now time.Time) (bool, error)
	SaveSync(ctx context.Context, connectionID uuid.UUID, lastReadingAt *time.Time) error
	IngestHistory(ctx context.Context, patientID uuid.UUID, in []domain.ReadingInput) (int, error)
}

// Waker wakes a background job (the sync, or the push outbox) at once.
type Waker interface{ Wake() }

// Service connects Dexcom accounts and syncs them. A nil Service is a server
// where Dexcom is not configured: it answers ErrProviderUnavailable.
type Service struct {
	store    Store
	client   *Client
	box      *encryption.Box
	stateKey []byte
	sync     Waker // the job that calls Sync
	push     Waker // sends the warning of a lost authorisation
	log      *slog.Logger
	now      func() time.Time
}

func NewService(store Store, client *Client, box *encryption.Box, secret []byte, sync, push Waker, log *slog.Logger) *Service {
	return &Service{store: store, client: client, box: box, stateKey: stateKey(secret), sync: sync, push: push, log: log, now: time.Now}
}

// Start returns the Dexcom page where the patient signs in and allows Voltik
// to read the account. A patient with another sensor in use must first agree
// to replace it: there is only one at a time (UC079).
func (s *Service) Start(ctx context.Context, a domain.Account, replace bool) (string, error) {
	if s == nil {
		return "", domain.ErrProviderUnavailable
	}
	if a.PatientID == nil {
		return "", domain.ErrPatientProfileNotFound
	}
	if !replace {
		devices, err := s.store.ListDevices(ctx, *a.PatientID)
		if err != nil {
			return "", err
		}
		for _, d := range devices {
			if d.DeviceType == domain.DeviceCGM && d.InUse() && d.ConnectedAccount == nil {
				return "", domain.ErrActiveSensorExists
			}
		}
	}
	st := state{patient: *a.PatientID, replace: replace, expires: s.now().Add(stateLifetime)}
	return s.client.authorizeURL(st.encode(s.stateKey)), nil
}

// Seal protects the code that Dexcom gave with this state, on its way to the
// app through the browser. Another app may take that address: what it gets does
// not open with the state of anyone else, so it can't bring this account to them.
func (s *Service) Seal(code, stateText string) (string, error) {
	if s == nil {
		return "", domain.ErrProviderUnavailable
	}
	return base64.RawURLEncoding.EncodeToString(s.box.Seal(code, codeContext(stateText))), nil
}

func codeContext(stateText string) string { return "dexcom code " + stateText }

// Finish connects the account with the code that Dexcom gave, sealed. The state
// has to be one that Start made for this same patient, less than 10 minutes ago.
func (s *Service) Finish(ctx context.Context, a domain.Account, sealedCode, stateText string) (domain.Device, error) {
	if s == nil {
		return domain.Device{}, domain.ErrProviderUnavailable
	}
	if a.PatientID == nil {
		return domain.Device{}, domain.ErrPatientProfileNotFound
	}
	st, ok := parseState(s.stateKey, stateText, s.now())
	if !ok || st.patient != *a.PatientID || len(sealedCode) > maxCodeLength {
		return domain.Device{}, domain.ErrLinkExpired
	}
	sealed, err := base64.RawURLEncoding.DecodeString(sealedCode)
	if err != nil {
		return domain.Device{}, domain.ErrLinkExpired
	}
	code, err := s.box.Open(sealed, codeContext(stateText))
	if err != nil || code == "" {
		return domain.Device{}, domain.ErrLinkExpired
	}
	// The code works only once. The patient may close the app, but the account gets connected.
	ctx, cancel := context.WithTimeout(context.WithoutCancel(ctx), renewTimeout)
	defer cancel()
	t, err := s.client.exchange(ctx, code)
	if errors.Is(err, errGrant) {
		return domain.Device{}, domain.ErrLinkExpired
	}
	if err != nil {
		return domain.Device{}, fmt.Errorf("%w: %w", domain.ErrServiceUnavailable, err)
	}
	d, err := s.store.ConnectAccount(ctx, *a.PatientID, domain.ProviderDexcom, domain.DexcomBrandModel, s.seal(*a.PatientID, t), st.replace)
	if err == nil {
		s.sync.Wake()
	}
	return d, err
}

func accessContext(patientID uuid.UUID) string  { return "dexcom access " + patientID.String() }
func refreshContext(patientID uuid.UUID) string { return "dexcom refresh " + patientID.String() }

func (s *Service) seal(patientID uuid.UUID, t tokens) domain.SealedTokens {
	return domain.SealedTokens{
		Access:    s.box.Seal(t.Access, accessContext(patientID)),
		Refresh:   s.box.Seal(t.Refresh, refreshContext(patientID)),
		ExpiresAt: s.now().Add(time.Duration(t.ExpiresIn) * time.Second),
	}
}

// Sync is the job of UC082: it asks every account that is due for its new readings.
//
// shortcut: one account at a time. Dexcom allows 5 until it approves the app; with many, sync several at once.
func (s *Service) Sync(ctx context.Context) {
	for ctx.Err() == nil {
		now := s.now()
		c, err := s.store.ClaimConnection(ctx, domain.ProviderDexcom, now, now.Add(SyncEvery))
		if errors.Is(err, domain.ErrNotFound) {
			return
		}
		if err != nil {
			s.log.Warn("dexcom: could not read the accounts to sync", "error", err)
			return
		}
		stored, err := s.syncAccount(ctx, c)
		switch {
		case errors.Is(err, errEnded):
		case err != nil:
			s.log.Warn("dexcom: sync failed, it is tried again in the next one", "connection_id", c.ID, "stored", stored, "error", err)
		case stored > 0:
			s.log.Info("dexcom: readings stored", "connection_id", c.ID, "stored", stored)
		}
	}
}

// errEnded: the connection is over, or has other tokens by now. Nothing is left to do with this one.
var errEnded = errors.New("dexcom: the connection ended")

func (s *Service) syncAccount(ctx context.Context, c domain.AccountConnection) (stored int, err error) {
	ctx, cancel := context.WithTimeout(ctx, syncTimeout)
	defer cancel()
	access, err := s.box.Open(c.Tokens.Access, accessContext(c.PatientID))
	if err != nil {
		return 0, err // not our key: the tokens stay, for when the right one is back
	}
	renewed := false
	if !s.now().Add(renewBefore).Before(c.Tokens.ExpiresAt) {
		if access, err = s.renew(ctx, &c); err != nil {
			return 0, err
		}
		renewed = true
	}
	start, end, ok, err := s.client.dataRange(ctx, access)
	if errors.Is(err, errUnauthorized) && !renewed {
		if access, err = s.renew(ctx, &c); err != nil {
			return 0, err
		}
		start, end, ok, err = s.client.dataRange(ctx, access)
	}
	if err != nil {
		return 0, err
	}
	if !ok {
		return 0, s.store.SaveSync(ctx, c.ID, nil)
	}
	end = end.Truncate(time.Second).Add(time.Second) // the end of a range is not part of it
	// The first time, and once a day, the last 30 days there are. Otherwise, what is new.
	from := end.Add(-maxWindow)
	if c.LastReadingAt != nil {
		recent := c.LastReadingAt.Add(-overlap)
		today := c.LastSyncedAt != nil && !c.LastSyncedAt.Before(s.now().UTC().Truncate(24*time.Hour))
		if today || recent.Before(from) {
			from = recent
		}
	}
	if from.Before(start) {
		from = start
	}
	for from.Before(end) {
		to := from.Add(maxWindow)
		if to.After(end) {
			to = end
		}
		records, err := s.client.readings(ctx, access, from, to)
		if err != nil {
			return stored, err
		}
		n, last, err := s.keep(ctx, c, records)
		stored += n
		if err != nil {
			return stored, err
		}
		if err := s.store.SaveSync(ctx, c.ID, last); err != nil {
			return stored, err
		}
		from = to
	}
	return stored, nil
}

// keep stores the records, and says how many were new and when the newest was measured.
func (s *Service) keep(ctx context.Context, c domain.AccountConnection, records []record) (stored int, last *time.Time, err error) {
	now := s.now()
	var in []domain.ReadingInput
	refused := 0
	for _, rec := range records {
		r, ok := rec.reading(c.DeviceID)
		if !ok {
			continue // the sensor had no value then, for example while it warmed up
		}
		if code, _ := r.Check(now); code != "" {
			refused++
			continue
		}
		in = append(in, r)
		if last == nil || r.MeasuredAt.After(*last) {
			last = &r.MeasuredAt
		}
	}
	if refused > 0 {
		s.log.Warn("dexcom: readings that Voltik does not accept", "connection_id", c.ID, "refused", refused)
	}
	for len(in) > 0 {
		n := min(len(in), domain.MaxBatchItems)
		added, err := s.store.IngestHistory(ctx, c.PatientID, in[:n])
		stored += added
		if err != nil {
			return stored, nil, err
		}
		in = in[n:]
	}
	return stored, last, nil
}

// renew gets new tokens and saves them, and returns the access token. Each
// refresh token works only once, so once Dexcom answers, the new ones have to
// be saved even if the API is stopping. When Dexcom no longer accepts the
// account, the patient is warned (UC082 A2).
func (s *Service) renew(ctx context.Context, c *domain.AccountConnection) (string, error) {
	ctx, cancel := context.WithTimeout(context.WithoutCancel(ctx), renewTimeout)
	defer cancel()
	refreshToken, err := s.box.Open(c.Tokens.Refresh, refreshContext(c.PatientID))
	if err != nil {
		return "", err
	}
	t, err := s.client.refresh(ctx, refreshToken)
	if errors.Is(err, errGrant) {
		lost, err := s.store.LoseAuthorisation(ctx, *c, s.now())
		if err != nil {
			return "", err
		}
		if lost {
			s.log.Info("dexcom: the account has to be connected again", "connection_id", c.ID)
			s.push.Wake()
		}
		return "", errEnded
	}
	if err != nil {
		return "", err
	}
	sealed := s.seal(c.PatientID, t)
	saved, err := s.store.RenewTokens(ctx, c.ID, c.Tokens, sealed)
	for err != nil { // the old token is spent: without these the patient would have to sign in again
		s.log.Warn("dexcom: could not save the new tokens", "connection_id", c.ID, "error", err)
		select {
		case <-ctx.Done():
			return "", err
		case <-time.After(saveAgain):
			saved, err = s.store.RenewTokens(ctx, c.ID, c.Tokens, sealed)
		}
	}
	if !saved {
		return "", errEnded
	}
	c.Tokens = sealed
	return t.Access, nil
}
