package iris

import (
	"fmt"
	"regexp"
	"strings"
	"time"
	"unicode"

	"golang.org/x/text/unicode/norm"
)

// removed replaces an identifier that was in the question.
const removed = "[removido]"

var (
	emailPattern = regexp.MustCompile(`[^\s@<>(),;:"]+@[^\s@<>(),;:"]+`)
	uuidPattern  = regexp.MustCompile(`(?i)\b[0-9a-f]{8}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{4}-?[0-9a-f]{12}\b`)
	// Phone, health user, tax and card numbers: 9 digits or more, however they are grouped.
	numberPattern = regexp.MustCompile(`\+?\(?\d(?:[ .()-]{0,3}\d){8,}`)
	wordPattern   = regexp.MustCompile(`[\p{L}\p{M}]+`)
	// In every sentence, and they identify nobody.
	particles = map[string]bool{"da": true, "de": true, "do": true, "das": true, "dos": true}
)

// redact takes the identifiers out of a question: emails, ids, long numbers,
// the birth date and the words of the names given. A name that Voltik does not
// know cannot be told from any other word: docs/adr/0012 explains this limit.
func redact(question string, names []string, birthDate time.Time) string {
	q := emailPattern.ReplaceAllString(norm.NFC.String(question), removed)
	q = uuidPattern.ReplaceAllString(q, removed)
	q = birthDatePattern(birthDate).ReplaceAllString(q, removed)
	q = numberPattern.ReplaceAllString(q, removed)

	known := map[string]bool{}
	for _, name := range names {
		for _, w := range wordPattern.FindAllString(norm.NFC.String(name), -1) {
			if w = fold(w); len(w) > 1 && !particles[w] { // a letter alone is an initial
				known[w] = true
			}
		}
	}
	return wordPattern.ReplaceAllStringFunc(q, func(w string) string {
		if known[fold(w)] {
			return removed
		}
		return w
	})
}

var months = [...]string{"janeiro|january", "fevereiro|february", "março|marco|march", "abril|april", "maio|may", "junho|june",
	"julho|july", "agosto|august", "setembro|september", "outubro|october", "novembro|november", "dezembro|december"}

// birthDatePattern matches the birth date in the ways people write it, and the
// birth year alone.
func birthDatePattern(b time.Time) *regexp.Regexp {
	d, m, y := fmt.Sprintf("0?%d", b.Day()), fmt.Sprintf("0?%d", int(b.Month())), b.Year()
	month := "(?:" + months[b.Month()-1] + ")"
	year := fmt.Sprintf("(?:%d|%02d)", y, y%100)
	const ordinal, sep = "(?:º|st|nd|rd|th)?", `(?:\s*[/.-]\s*|\s+)`
	return regexp.MustCompile(`(?i)\b` + d + ordinal + `\s+(?:de\s+|of\s+)?` + month + fmt.Sprintf(`(?:,?\s+(?:de\s+)?%d)?`, y) +
		`|\b` + month + `\s+` + d + ordinal + fmt.Sprintf(`\b(?:,?\s+%d)?`, y) +
		`|\b(?:` + d + sep + m + `|` + m + sep + d + `)` + sep + year + `\b` +
		fmt.Sprintf(`|\b%d(?:`, y) + sep + m + sep + d + `)?\b`)
}

// fold makes "José" and "JOSE" the same word.
func fold(w string) string {
	return strings.Map(func(r rune) rune {
		if unicode.Is(unicode.Mn, r) {
			return -1
		}
		return unicode.ToLower(r)
	}, norm.NFD.String(w))
}
