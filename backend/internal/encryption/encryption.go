// Package encryption protects the secrets that the API has to read again, such
// as the tokens of a Dexcom account, before they go into the database.
package encryption

import (
	"crypto/aes"
	"crypto/cipher"
	"crypto/rand"
	"encoding/base64"
	"encoding/hex"
	"errors"
	"strings"
)

// KeySize is the length of the key, in bytes (AES-256).
const KeySize = 32

// ErrKey is a key with the wrong format. It never says what the key was.
var ErrKey = errors.New("must be 32 random bytes in hexadecimal or base64 (openssl rand -hex 32)")

// ErrOpen means the data was not encrypted with this key and this context, or was changed since.
var ErrOpen = errors.New("could not decrypt: another key, another owner, or changed data")

// ParseKey reads a key written in hexadecimal or base64.
func ParseKey(s string) ([]byte, error) {
	s = strings.TrimSpace(s)
	if b, err := hex.DecodeString(s); err == nil && len(b) == KeySize {
		return b, nil
	}
	if b, err := base64.StdEncoding.DecodeString(s); err == nil && len(b) == KeySize {
		return b, nil
	}
	return nil, ErrKey
}

// Box encrypts and decrypts with AES-256-GCM.
type Box struct{ aead cipher.AEAD }

func NewBox(key []byte) (*Box, error) {
	if len(key) != KeySize {
		return nil, ErrKey
	}
	block, err := aes.NewCipher(key)
	if err != nil {
		return nil, err
	}
	aead, err := cipher.NewGCM(block)
	if err != nil {
		return nil, err
	}
	return &Box{aead: aead}, nil
}

// Seal encrypts the text. The result starts with its random nonce. The context
// says what the text is and whose: without the same one it does not open, so a
// value copied to another patient's row is useless there.
func (b *Box) Seal(text, context string) []byte {
	nonce := make([]byte, b.aead.NonceSize())
	_, _ = rand.Read(nonce) // never fails: crypto/rand stops the program instead
	return b.aead.Seal(nonce, nonce, []byte(text), []byte(context))
}

// Open decrypts what Seal returned.
func (b *Box) Open(sealed []byte, context string) (string, error) {
	n := b.aead.NonceSize()
	if len(sealed) < n {
		return "", ErrOpen
	}
	text, err := b.aead.Open(nil, sealed[:n], sealed[n:], []byte(context))
	if err != nil {
		return "", ErrOpen
	}
	return string(text), nil
}
