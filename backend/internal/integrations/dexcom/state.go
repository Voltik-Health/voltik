package dexcom

import (
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"encoding/base64"
	"encoding/binary"
	"time"

	"github.com/google/uuid"
)

// How long the patient has to sign in at Dexcom.
const stateLifetime = 10 * time.Minute

// The state travels with the patient to Dexcom and back. It says whose
// connection it is and when it stops working, and it is signed: nobody can
// make one for someone else. Without it, a person could send the address of
// their own Dexcom account to a patient, whose Voltik would then show another
// person's readings, or the other way round.
type state struct {
	patient uuid.UUID
	replace bool // the patient agreed to replace the sensor in use
	expires time.Time
}

const stateSize = 16 + 1 + 8 + 8 // patient, replace, expiry, random

// stateKey derives the signing key from the secret of the API.
func stateKey(secret []byte) []byte {
	mac := hmac.New(sha256.New, secret)
	mac.Write([]byte("voltik dexcom state v1"))
	return mac.Sum(nil)
}

func signature(key, payload []byte) []byte {
	mac := hmac.New(sha256.New, key)
	mac.Write(payload)
	return mac.Sum(nil)
}

func (s state) encode(key []byte) string {
	b := make([]byte, stateSize, stateSize+sha256.Size)
	copy(b, s.patient[:])
	if s.replace {
		b[16] = 1
	}
	binary.BigEndian.PutUint64(b[17:], uint64(s.expires.Unix()))
	_, _ = rand.Read(b[25:])
	return base64.RawURLEncoding.EncodeToString(append(b, signature(key, b)...))
}

// parseState reads a state signed with this key that has not expired.
func parseState(key []byte, text string, now time.Time) (state, bool) {
	b, err := base64.RawURLEncoding.DecodeString(text)
	if err != nil || len(b) != stateSize+sha256.Size || !hmac.Equal(signature(key, b[:stateSize]), b[stateSize:]) {
		return state{}, false
	}
	s := state{patient: uuid.UUID(b[:16]), replace: b[16] == 1, expires: time.Unix(int64(binary.BigEndian.Uint64(b[17:])), 0)}
	return s, now.Before(s.expires)
}
