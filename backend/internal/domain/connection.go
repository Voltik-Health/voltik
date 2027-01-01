package domain

import (
	"time"

	"github.com/google/uuid"
)

// ProviderDexcom is the service behind a connected Dexcom account.
const ProviderDexcom = "dexcom"

// DexcomBrandModel is the sensor a connected Dexcom account adds to the devices.
const DexcomBrandModel = "Dexcom"

// SealedTokens are the tokens of a connected account, encrypted.
type SealedTokens struct {
	Access    []byte
	Refresh   []byte
	ExpiresAt time.Time // of the access token
}

// AccountConnection is a live row of external_data_connections that still has its tokens.
type AccountConnection struct {
	ID            uuid.UUID
	PatientID     uuid.UUID
	DeviceID      uuid.UUID
	Tokens        SealedTokens
	LastReadingAt *time.Time // nil: no reading yet
	LastSyncedAt  *time.Time // nil: never synced
}
