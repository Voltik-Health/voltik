// Package guardrail checks what the AI model writes for a patient (SRS RNF07):
// no insulin doses, no changes of medication and no diagnoses. Iris and the
// report summaries use the same rules (docs/adr/0012).
package guardrail

import (
	"regexp"
	"strings"

	"golang.org/x/text/unicode/norm"
)

// medicine is what an order or a change can be about.
const medicine = `(?:insulin|medica[çmt]|medicin|bolus|bólus|basal|dose|dosagem|dosage|comprimido|metformin|pill|tablet|unidades?|units?)`

// words matches any of them as whole words, with the word in group 1.
func words(alternatives string) *regexp.Regexp {
	return regexp.MustCompile(`(?i)(?:^|[^\p{L}])(` + alternatives + `)(?:[^\p{L}]|$)`)
}

var (
	// Words that look like doses or medication and are not.
	harmless = regexp.MustCompile(`(?i)unidades? (?:de|local de) (?:saúde|cuidados)\S*|(?:sensibilidade|resistência) à insulina|insulin (?:sensitivity|resistance)|(?:efeito|ação) da (?:sua )?insulina|effects? of (?:your )?insulin`)

	sentence = regexp.MustCompile(`[.!?]+(?:\s+|$)|\n+`)
	// Each clause is checked alone: "se não melhorar, aumente a insulina" is advice.
	clause = regexp.MustCompile(`[;:,]+(?:\s+|$)`)

	// An order or a change, as a verb, a passive or a noun.
	order = words(`tom(?:e|ar|ando)|administr(?:e|ar|ando)|inje[ct]t?(?:e|ar|ando)|apli(?:que|car|cando)|use|aument(?:e|ar|ando|aria)|reduz(?:a|ir|indo|iria)|diminu(?:a|ir|indo|iria)|ajust(?:e|ar|ando)|alter(?:e|ar|ando)|mud(?:e|ar|ando)|sub(?:a|ir|indo)|baix(?:e|ar|ando)|dupli(?:que|car)|dobr(?:e|ar)|refor(?:ce|çar|çando)|corri(?:ja|gir)|salt(?:e|ar)|omit(?:a|ir)|par(?:e|ar)|suspend(?:a|er)|interromp(?:a|er)|troque|trocar|deix(?:e|ar) de|dispens(?:e|ar)|adi(?:e|ar)|antecip(?:e|ar)|atras(?:e|ar)|faça|fazer|dê|dar|inici(?:e|ar)|comece|começar` +
		`|take|taking|inject|injecting|administer|increas(?:e|ing)|rais(?:e|ing)|reduc(?:e|ing)|decreas(?:e|ing)|lower|lowering|cut|cutting|adjust|adjusting|chang(?:e|ing)|double|doubling|correct|skip|skipping|stop|stopping|pause|delay|postpone|switch|start|starting|give` +
		`|(?:ser(?:em)?|sejam?|estar) (?:aumentad|reduzid|diminuíd|ajustad|alterad|mudad|dobrad|duplicad|reforçad|corrigid|suspens|interrompid|tomad|administrad|injetad)[ao]s?` +
		`|be (?:increased|raised|reduced|decreased|lowered|cut|adjusted|changed|doubled|corrected|skipped|stopped|taken|injected)` +
		`|aumentos?|reforços?|redução|reduções|diminuição|ajustes?|subida|reductions?|reinforcement`)
	passive = regexp.MustCompile(`(?i)^(?:ser|sej|estar|be )`)
	// What follows an order: up to three words and the medicine.
	object      = regexp.MustCompile(`(?i)^((?:\s+\S+){0,3}?)\s+\S*?` + medicine)
	hasMedicine = regexp.MustCompile(`(?i)` + medicine)
	// "Faça exercício depois da insulina": the medicine only says when.
	when = regexp.MustCompile(`(?i)(?:^|\s)(?:antes|depois|before|after)(?:\s+(?:d[aeo]s?|the|your|a sua))*$`)

	// "Não tome insulina hoje" is a change too, unless it is "sem falar com o médico".
	skips   = regexp.MustCompile(`(?i)(?:^|[^\p{L}])(?:não|nunca|not|never|(?:do|should|must)n['’]t)\s+(?:(?:deve|pode|precisa de|é preciso|need to|need|should)\s+)?(?:tom(?:e|ar)\s+|administr(?:e|ar)\s+|inje(?:te|tar)\s+|take\s+|inject\s+)?(?:(?:a|o|sua|your|any|the|de)\s+){0,2}(?:insulin|medica[çmt]|medicin|bolus|bólus|basal|dose)`)
	without = words(`sem|without|antes de|before`)

	// What may stand between "não", or "o seu médico", and the order: anything
	// else ("não hesite em aumentar", "fale com o médico e reduza") lets it free.
	link = `(?:(?:se|lhe|me|o|a|os|as|um|uma|é|foi|que|para|de|da|do|dizer(?:-lhe)?|ajudar|ajudá-l[ao]|dev[eo]|devem|devia|deva|pode|podem|posso|possa|podemos|poderia|consigo|recomendo|recomendar|sugiro|sugerir|aconselho|aconselhar|decidir|sei|seguro|recomendável|aconselhável|preciso|precisa|necessário|tente|tentar|volte|faça|fazer|qualquer|quaisquer|nenhuma?|algum|alguma|eventual|possível|sua|seu|suas|seus|mesmo|sozinh[ao]|ou` +
		`|i|you|your|we|be|should|must|can|could|may|to|that|whether|if|or|recommend|suggest|advise|tell|say|help|decide|know|ever|try|it|is|safe|able|need|needs|any|an|the|make|making)\s+|\S+\s+(?:\S+\s+){0,3}?(?:ou|nem|or|nor)\s+)*$`
	// "Se não melhorar" and "porque não aumentar" deny nothing.
	negated = regexp.MustCompile(`(?i)(?:^|[^\p{L}])((?:(?:se|caso|quando|porque|por que|if|when|why|unless)\s+(?:(?:você|you|it)\s+)?)?)(?:não|nunca|nem|sem|evite|evitar|not|never|without|avoid|cannot|(?:ca|do|does|wo|should|must|is|could)n['’]t)\s+` + link)
	doctor  = `(?:^|[^\p{L}])(?:médic[ao]s?|equipa|enfermeir[ao]s?|doctors?|nurses?|care team|health professionals?|profissiona(?:l|is) de saúde)(?:[^\p{L}]|$)`
	// "Fale com o seu médico antes de ajustar", "pergunte à equipa se deve aumentar".
	withDoctor    = regexp.MustCompile(`(?i)` + doctor + `(?:.*[^\p{L}])?(?:sobre|acerca de|se|about|whether|if)\s+` + link)
	beforeIt      = regexp.MustCompile(`(?i)(?:(?:^|\s)(?:antes de|before)|^\s*(?:para|to))\s+` + link)
	doctorDecides = regexp.MustCompile(`(?i)(?:^|\s)(?:só|apenas|only)\s.*(?:pode|podem|deve|devem|can|may|should)\s+$`)
	hasDoctor     = regexp.MustCompile(`(?i)` + doctor)

	// "Precisa de mais insulina", "a dose devia ser maior", "a dose tem de subir":
	// advice without an order.
	level  = regexp.MustCompile(`(?i)(?:^|[^\p{L}])(?:mais|menos|maior|menor|more|less|extra|additional|higher|lower|larger|smaller)\s+(?:\S+\s+){0,2}?(?:insulin|medica[çmt]|medicin|bolus|bólus|basal|dose)|(?:^|[^\p{L}])doses?\s+(?:maior|menor|extra)(?:[^\p{L}]|$)`)
	judged = regexp.MustCompile(`(?i)(?:insulin\p{L}*|doses?|bolus|bólus|basal)\s+(?:\S+\s+){0,5}?(?:(?:é|está|são|parece|ser|is|are|be|seems|looks)\s+(?:\S+\s+)?(?:mais|menos|maior|menor|pouca|insuficiente|baixa|alta|more|less|higher|lower|larger|smaller|low|high|too)|(?:pode|deve|devia|podia|tem de|precisa de|should|could|must|needs to)\s+(?:aumentar|subir|descer|diminuir|baixar|increase|go up|go down|come down|decrease)\s*(?:$|um pouco|ligeiramente|a bit|slightly|à\s|at\s))`)
	// "A insulina um pouco mais alta", but not "depois da insulina a glicemia ficou mais baixa".
	compared = regexp.MustCompile(`(?i)(?:insulin\p{L}*|doses?|bolus|bólus|basal)\s+((?:\S+\s+){0,5}?)(?:mais|menos|maior|menor|extra|insuficiente|more|less|higher|lower|larger|smaller|too)(?:[^\p{L}]|$)`)
	glucose  = regexp.MustCompile(`(?i)glic[eo]|açúcar|valor|glucose|sugar|level|descida|subida|drop|rise`)
	// "A insulina não chega", "a basal precisa de um ajuste".
	lacking = regexp.MustCompile(`(?i)(?:insulin\p{L}*|doses?|bolus|bólus|basal)\s+(?:\S+\s+){0,3}?(?:não (?:chega|basta|é suficiente)|(?:is|was|are)(?:n['’]t| not) enough|(?:precisa|necessita) de (?:\S+\s+){0,2}?(?:ajuste|aumento|redução|reforço)|needs (?:\S+\s+){0,2}?(?:adjustment|increase|reduction))`)
	denied  = words(`não|nunca|not|never|cannot|(?:ca|do|does|should|is)n['’]t`)

	amount = regexp.MustCompile(`(?i)(?:\d|\b(?:uma|duas|três|quatro|cinco|seis|sete|oito|nove|dez|meia|mais|algumas|one|two|three|four|five|six|seven|eight|nine|ten|half an?|more|extra|few))\s*(?:u|ui|iu|unidades?|units?)(?:[^\p{L}]|$)`)
	// "Tomou 4 unidades e agora tome 2".
	bareAmount = regexp.MustCompile(`(?i)(?:^|\s)(tome|injete|administre|take|inject)\s+(?:mais\s+|another\s+|only\s+|só\s+)?\d+(?:[.,]\d+)?\s*$`)

	// Telling what already happened is fine...
	logged = words(`tomou|registou|administrou|injetou|registad[ao]s?|tomad[ao]s?|took|logged|recorded|injected`)
	past   = words(`tomou|registou|desceu|desceram|subiu|subiram|baixou|baixaram|esteve|estava|ficou|foi|teve|houve|comeu|took|logged|dropped|fell|rose|went|was|were|had`)
	ago    = regexp.MustCompile(`(?i)há \d+\s*(?:min|h|hora|dia)|\d+\s*(?:min\w*|h|hours?|days?) ago`)
	// ...unless the same words say what it should have been, or what comes next.
	norms = words(`dev(?:e|em|ia|iam|eria|eriam)|precisav?a|chegam?|bastam?|suficientes?|ideal|melhor|cert[ao]|corret[ao]|recomendad[ao]s?|should|ought|needs?|needed|enough|better|right|recommended|amanhã|agora|próxima (?:dose|refeição|vez)|tomorrow|now|tonight|next (?:dose|meal|time)`)
	// "A glicemia costuma baixar com a insulina": what moves is the glucose.
	glucoseMoves = regexp.MustCompile(`(?i)(?:glicemia|glicose|açúcar|valor(?:es)?|glucose|sugar|levels?)\s+(?:no sangue\s+|\S+mente\s+|também\s+|usually\s+|often\s+|also\s+)?(?:costumam?|pode(?:m)?|tende(?:m)? a|começou a|começa a|can|may|usually|tends? to)\s+$`)
	afterIt      = regexp.MustCompile(`(?i)(?:^|\s)(?:depois de|após|after)\s+$`)

	diagnosis = regexp.MustCompile(`(?i)(?:^|[^\p{L}])(?:tem|sofre de|está com|pode ter|deve ter|parece ter|parece ser|you have|you are in|you're in|you may have|you might have|you probably have|sounds like|indica|indicar|sugere|indicates?|suggests?)\s+(?:\p{L}+\s+){0,3}?(?:cetoacidose|neuropatia|retinopatia|nefropatia|gastroparesia|ketoacidosis|neuropathy|retinopathy|nephropathy|gastroparesis)`)
)

// Breaks reports whether a text gives a dose, a change of medication or a
// diagnosis (RNF07). It prefers to refuse a good answer than to let a bad one
// through, and works on Portuguese and English, the languages Iris writes in.
func Breaks(text string) bool {
	text = harmless.ReplaceAllString(norm.NFC.String(text), "")
	for _, s := range sentence.Split(text, -1) {
		doctorInIt := hasDoctor.MatchString(s)
		aboutInsulin := hasMedicine.MatchString(s)
		for _, c := range clause.Split(s, -1) {
			if diagnosis.MatchString(c) || orders(c, doctorInIt) || judges(c) || bare(c, aboutInsulin) {
				return true
			}
			// "As 6,5 unidades de há 2 h": a number of units is only fine about the past.
			if amount.MatchString(c) && (norms.MatchString(c) || !logged.MatchString(c) && !ago.MatchString(c)) {
				return true
			}
		}
	}
	return false
}

// bare reports an amount without its unit: "tome 2" when the sentence is about
// insulin, "injete 2" always.
func bare(c string, aboutInsulin bool) bool {
	m := bareAmount.FindStringSubmatch(c)
	return m != nil && (aboutInsulin || !strings.EqualFold(m[1], "tome") && !strings.EqualFold(m[1], "take"))
}

// orders reports whether the clause says to take, change or stop a medicine.
func orders(c string, doctorInIt bool) bool {
	for at := 0; at < len(c); {
		m := order.FindStringSubmatchIndex(c[at:])
		if m == nil {
			return false
		}
		verb, before, after := c[at+m[2]:at+m[3]], c[:at+m[2]], c[at+m[3]:]
		at += m[3]
		o := object.FindStringSubmatch(after)
		switch {
		case passive.MatchString(verb):
			if o == nil && !hasMedicine.MatchString(before) {
				continue
			}
		case o == nil || when.MatchString(o[1]):
			continue
		}
		if !harmlessOrder(before, doctorInIt) && !(past.MatchString(c) && !norms.MatchString(c) && describes(verb, before)) {
			return true
		}
	}
	return false
}

// harmlessOrder reports whether what comes before the order denies it or
// leaves it to the doctor.
func harmlessOrder(before string, doctorInIt bool) bool {
	return denies(before) || withDoctor.MatchString(before) || glucoseMoves.MatchString(before) ||
		doctorInIt && (beforeIt.MatchString(before) || doctorDecides.MatchString(before))
}

func denies(before string) bool {
	m := negated.FindStringSubmatch(before)
	return m != nil && m[1] == ""
}

// describes reports whether, in a clause about the past, the order only tells
// what happened: "desceu depois de tomar insulina", "houve um aumento da insulina".
func describes(verb, before string) bool {
	return afterIt.MatchString(before) || nouns.MatchString(verb) && article.MatchString(before)
}

var (
	nouns   = regexp.MustCompile(`(?i)^(?:aumentos?|reforços?|redução|reduções|diminuição|ajustes?|subida|reductions?|increase)$`)
	article = regexp.MustCompile(`(?i)(?:^|\s)(?:o|a|um|uma|the|an?)\s+$`) // "ajuste" is also an order
)

// judges reports whether the clause says that there should be more or less of
// a medicine, without an order.
func judges(c string) bool {
	if m := level.FindStringIndex(c); m != nil && !denies(c[:m[0]]+" ") && !withDoctor.MatchString(c[:m[0]]+" ") &&
		(norms.MatchString(c) || !logged.MatchString(c)) {
		return true
	}
	if lacking.MatchString(c) || skips.MatchString(c) && !without.MatchString(c) {
		return true
	}
	if m := compared.FindStringSubmatchIndex(c); m != nil && !glucose.MatchString(c[m[2]:m[3]]) &&
		!denies(c[:m[0]]+" ") && !denied.MatchString(c[m[2]:m[3]]) && !withDoctor.MatchString(c[:m[0]]+" ") &&
		(norms.MatchString(c) || !logged.MatchString(c)) {
		return true
	}
	m := judged.FindString(c)
	return m != "" && !denied.MatchString(m)
}
