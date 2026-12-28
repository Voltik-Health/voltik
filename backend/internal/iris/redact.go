package iris

import (
	"fmt"
	"regexp"
	"strings"
	"time"
	"unicode"
	"unicode/utf8"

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
	// Surnames that are also everyday words: "Como foram os últimos dias?" of António Dias.
	common = func() map[string]bool {
		m := map[string]bool{}
		for _, w := range strings.Fields(`dias passos leite branco baixo alto alta forte fortes grande magro gordo novo novos velho bom boa certo
			claro doce salgado seco pimenta farinha batata vinho mel sal luz paz mar rio fonte fontes monte campos campo ramos rocha serra vale
			reis santos cruz porto ponte costa neves guerra leal bravo alegre feio nobre valente franco ventura ferro prata calado amado
			coelho carneiro cordeiro lobo gato pinto day days may young long low rice brown white black green best good price`) {
			m[w] = true
		}
		return m
	}()
)

// redact takes the identifiers out of a question: emails, ids, long numbers,
// the birth date and the words of the names given (an everyday word like "dias"
// only when it is written as a name). A name that Voltik does not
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
	at := wordPattern.FindAllStringIndex(q, -1)
	// next is the closest word that is not a particle, before (-1) or after (1).
	next := func(i, step int) string {
		for i += step; i >= 0 && i < len(at); i += step {
			if w := fold(q[at[i][0]:at[i][1]]); !particles[w] {
				return w
			}
		}
		return ""
	}
	name := func(w string) bool { return known[w] && !common[w] }
	var b strings.Builder
	end := 0
	for i, p := range at {
		w := q[p[0]:p[1]]
		f := fold(w)
		first, _ := utf8.DecodeRuneInString(w)
		// An everyday word is only a name with a capital or beside another part of the name.
		if name(f) || known[f] && (unicode.IsUpper(first) || name(next(i, -1)) || name(next(i, 1))) {
			b.WriteString(q[end:p[0]] + removed)
			end = p[1]
		}
	}
	return b.String() + q[end:]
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
