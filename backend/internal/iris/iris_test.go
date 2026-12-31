package iris

import (
	"context"
	"encoding/json"
	"errors"
	"io"
	"log/slog"
	"net/http"
	"net/http/httptest"
	"regexp"
	"strings"
	"testing"
	"time"

	"github.com/google/uuid"

	"github.com/voltik/voltik/backend/internal/domain"
	"github.com/voltik/voltik/backend/internal/gemini"
	"github.com/voltik/voltik/backend/internal/guardrail"
)

var (
	ctx       = context.Background()
	patientID = uuid.MustParse("11111111-2222-4333-8444-555555555555")
	userID    = uuid.MustParse("66666666-7777-4888-9999-aaaaaaaaaaaa")
	otherID   = uuid.MustParse("bbbbbbbb-cccc-4ddd-8eee-ffffffffffff")
	manuel    = domain.Account{User: domain.User{ID: userID, FullName: "Manuel João Esteves"}, PatientID: &patientID}
	birthDate = time.Date(1968, 3, 2, 0, 0, 0, 0, time.UTC)
)

func ptr[T any](v T) *T { return &v }

// fakeStore has a name, an id or a note in every field that can hold one.
type fakeStore struct {
	now       time.Time
	noConsent bool
	latest    int // the latest value; 0 is no readings at all
	saved     []domain.IrisMessage
	claimed   bool
	insight   *string
}

func (f *fakeStore) HasActiveConsent(_ context.Context, id uuid.UUID, doc string) (bool, error) {
	return !f.noConsent && id == userID && doc == domain.DocExternalAIProcessing, nil
}
func (f *fakeStore) PatientCard(context.Context, uuid.UUID) (domain.PatientCard, error) {
	return domain.PatientCard{PatientID: patientID, UserID: userID, FullName: manuel.FullName, BirthDate: birthDate,
		Thresholds: domain.DefaultThresholds}, nil
}
func (f *fakeStore) KnownNames(context.Context, uuid.UUID) ([]string, error) {
	return []string{"Rosa Esteves", "Dra. Ana Marques"}, nil
}
func (f *fakeStore) ReadingPoints(_ context.Context, _ uuid.UUID, from, to time.Time) ([]domain.Point, error) {
	if f.latest == 0 {
		return nil, nil
	}
	var points []domain.Point
	for at := from; at.Before(to); at = at.Add(5 * time.Minute) {
		points = append(points, domain.Point{At: at, Value: 130})
	}
	points[len(points)-24].Value = 61 // 2 hours ago
	return points, nil
}
func (f *fakeStore) LatestReading(context.Context, uuid.UUID) (domain.GlucoseReading, error) {
	if f.latest == 0 {
		return domain.GlucoseReading{}, domain.ErrNotFound
	}
	return domain.GlucoseReading{PatientID: patientID, DeviceID: &otherID, ValueMgDl: f.latest, Trend: domain.TrendFalling,
		MeasuredAt: f.now.Add(-3 * time.Minute), IdempotencyKey: ptr("manuel-1")}, nil
}
func (f *fakeStore) LatestPrediction(context.Context, uuid.UUID, time.Time) (domain.GlucosePrediction, error) {
	return domain.GlucosePrediction{PatientID: patientID, HorizonMinutes: 30, PredictedMgDl: 112, CiLowMgDl: 90, CiHighMgDl: 134,
		PredictedRisk: domain.RiskNone, CreatedAt: f.now.Add(-3 * time.Minute)}, nil
}
func (f *fakeStore) ListMeals(context.Context, uuid.UUID, time.Time, time.Time) ([]domain.Meal, error) {
	return []domain.Meal{
		{ID: otherID, PatientID: patientID, MealType: "lunch", TotalCarbsG: 65, EatenAt: ptr(f.now.Add(-2 * time.Hour)),
			Notes: ptr("Almoço com a Rosa"), Items: []domain.MealItem{{ID: otherID, FoodName: "Arroz da avó Rosa"}}},
		{MealType: "dinner", TotalCarbsG: 999}, // planned, not eaten
	}, nil
}
func (f *fakeStore) ListInsulinLogs(context.Context, uuid.UUID, time.Time, time.Time) ([]domain.InsulinLog, []domain.InsulinDailyTotal, error) {
	return []domain.InsulinLog{{ID: otherID, PatientID: patientID, InsulinType: "rapid_bolus", DoseUnits: 6.5, Brand: ptr("Caneta do Manuel"),
		AdministeredAt: f.now.Add(-125 * time.Minute), Notes: ptr("Lembrar à Rosa: rosa@example.com")}}, nil, nil
}
func (f *fakeStore) ListActivities(context.Context, uuid.UUID, time.Time, time.Time) ([]domain.Activity, error) {
	return []domain.Activity{{ID: otherID, Name: "Caminhada com a Rosa", Intensity: "light", DurationMinutes: 30,
		StartedAt: f.now.Add(-26 * time.Minute)}}, nil
}
func (f *fakeStore) ActiveMinutes(context.Context, uuid.UUID, time.Time, time.Time) (int, error) {
	return 30, nil
}
func (f *fakeStore) NextPatientConsultation(context.Context, uuid.UUID, time.Time) (*time.Time, error) {
	return ptr(f.now.Add(4 * day)), nil
}
func (f *fakeStore) SaveIrisMessage(_ context.Context, m domain.IrisMessage) (domain.IrisMessage, error) {
	m.ID = otherID
	f.saved = append(f.saved, m)
	return m, nil
}
func (f *fakeStore) RateIrisMessage(context.Context, uuid.UUID, uuid.UUID, string) error { return nil }
func (f *fakeStore) ClaimIrisInsight(context.Context, uuid.UUID, time.Time, time.Time) (*string, bool, error) {
	first := !f.claimed
	f.claimed = true
	return f.insight, first, nil
}
func (f *fakeStore) SaveIrisInsight(_ context.Context, _ uuid.UUID, _ time.Time, text string) error {
	f.insight = &text
	return nil
}

// newService runs Iris with the real Gemini client against a server that
// answers with text and keeps the bodies it got. An empty text is a failure.
func newService(t *testing.T, store *fakeStore, text string) (*Service, *[]string) {
	t.Helper()
	var bodies []string
	server := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		body, _ := io.ReadAll(r.Body)
		bodies = append(bodies, r.URL.String()+"\n"+string(body))
		if text == "" {
			http.Error(w, `{"error":{"code":500,"message":"down"}}`, http.StatusInternalServerError)
			return
		}
		inner, _ := json.Marshal(map[string]string{"text": text})
		w.Header().Set("Content-Type", "application/json")
		_ = json.NewEncoder(w).Encode(map[string]any{"modelVersion": "gemini-test-001",
			"candidates": []any{map[string]any{"content": map[string]any{"parts": []any{map[string]any{"text": string(inner)}}}}}})
	}))
	t.Cleanup(server.Close)
	store.now = time.Date(2026, 10, 16, 15, 0, 0, 0, time.UTC)
	s := NewService(store, gemini.New("key", "gemini-test").WithBaseURL(server.URL), slog.New(slog.NewTextHandler(io.Discard, nil)))
	s.now = func() time.Time { return store.now }
	return s, &bodies
}

// The rule of DVT-84 that matters most: no name, email, id, birth date or note
// is in what is sent to Gemini, neither from the data nor from the question.
// The test reads the raw HTTP request.
func TestNothingIdentifiesThePatient(t *testing.T) {
	store := &fakeStore{latest: 120}
	s, bodies := newService(t, store, "Está tudo dentro do intervalo.")
	question := "Sou o MANUEL João, nasci a 2 de março de 1968 (02/03/1968), o meu email é manuel.esteves+voltik@example.com, " +
		"telefone +351 912 345 678 ou 912345678, id " + patientID.String() + " e a minha médica é a dra. Ana Marqués. " +
		"A Rosa perguntou como correu a semana?"
	m, err := s.Ask(ctx, manuel, question, "pt")
	if err != nil {
		t.Fatal(err)
	}
	if _, _, err := s.Insight(ctx, manuel, "pt"); err != nil {
		t.Fatal(err)
	}
	if len(*bodies) != 2 {
		t.Fatalf("%d requests, want 2", len(*bodies))
	}
	uuids := regexp.MustCompile(`(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}`)
	for _, body := range *bodies {
		if uuids.MatchString(body) || strings.Contains(body, "@") {
			t.Errorf("an id or an email was sent:\n%s", body)
		}
		for _, secret := range []string{"manuel", "joão", "esteves", "rosa", "marques", "marqués", "1968", "02/03", "de março",
			"912", "678", "caneta", "almoço com", "caminhada", "arroz", "lembrar", "idempotency", "patient_id", "999"} {
			if strings.Contains(strings.ToLower(body), secret) {
				t.Errorf("%q was sent:\n%s", secret, body)
			}
		}
	}
	// What is useful is still there.
	for _, want := range []string{"como correu a semana?", `\"mg_dl\":120`, `\"trend\":\"falling\"`, `há 3 min`, `\"carbs_g\":65`,
		`\"units\":6.5`, "há 2 h", "há 26 min", "daqui a 4 dias (2026-10-20)", `\"mg_dl\":112`, `\"low_episodes\"`, `\"min_mg_dl\":61`} {
		if !strings.Contains((*bodies)[0], want) {
			t.Errorf("%s was not sent:\n%s", want, (*bodies)[0])
		}
	}
	// The snapshot is exactly what was sent, and the patient's own words are kept as they are.
	sent, _ := json.Marshal(string(m.Snapshot))
	if !strings.Contains((*bodies)[0], strings.Trim(string(sent), `"`)) {
		t.Errorf("the snapshot is not what was sent:\n%s\n%s", m.Snapshot, (*bodies)[0])
	}
	if m.Question != question || m.ModelVersion != "gemini-test-001" || m.GuardrailTriggered {
		t.Errorf("saved = %+v", m)
	}
}

// The tip stays on the screen until midnight: nothing of this moment goes in it.
func TestTipOnlyGetsWhatIsTrueAllDay(t *testing.T) {
	s, bodies := newService(t, &fakeStore{latest: 52}, "Nas tardes de trabalho a glicemia costuma baixar.")
	if _, _, err := s.Insight(ctx, manuel, "pt"); err != nil {
		t.Fatal(err)
	}
	body := (*bodies)[0]
	for _, now := range []string{"latest_reading", "last_value_below_target", "forecast", "last_24_hours", "next_consultation", "há 3 min", `\"mg_dl\":52`} {
		if strings.Contains(body, now) {
			t.Errorf("%s went in the tip:\n%s", now, body)
		}
	}
	for _, want := range []string{"last_7_days", "last_7_days_by_time_of_day", "target_min_mg_dl", "o dia inteiro"} {
		if !strings.Contains(body, want) {
			t.Errorf("%s is missing:\n%s", want, body)
		}
	}
}

// António Dias can still ask about "os últimos dias".
func TestRedactKeepsEverydayWords(t *testing.T) {
	for _, c := range []struct{ name, question, want string }{
		{"António Dias", "Como foram os últimos dias?", "Como foram os últimos dias?"},
		{"António Dias", "Sou o Dias, como foram os últimos dias?", "Sou o [removido], como foram os últimos dias?"},
		{"António Dias", "sou o antonio dias", "sou o [removido] [removido]"},
		{"Rui dos Passos", "rui dos passos, dei 8000 passos", "[removido] dos [removido], dei 8000 passos"},
		{"Ana Leite", "Bebi leite com a Ana Leite", "Bebi leite com a [removido] [removido]"},
		{"Ana Leite", "BEBI LEITE", "BEBI [removido]"},
		{"Zé Branco", "Comi pão branco", "Comi pão branco"},
	} {
		if got := redact(c.question, []string{c.name}, birthDate); got != c.want {
			t.Errorf("redact(%q) of %s = %q, want %q", c.question, c.name, got, c.want)
		}
	}
}

func TestRedactKeepsTheQuestion(t *testing.T) {
	names := []string{"José da Luz", "Ana-Maria Sá"}
	for q, want := range map[string]string{
		"Porque estou com 250 mg/dL às 15:30?":            "Porque estou com 250 mg/dL às 15:30?",
		"Comi 65 g de hidratos da avó":                    "Comi 65 g de hidratos da avó",
		"O JOSE e a ana perguntaram":                      "O [removido] e a [removido] perguntaram",
		"Jose\u0301 está bem?":                            "[removido] está bem?",
		"Nasci em 1968":                                   "Nasci em [removido]",
		"I was born on March 2nd, 1968 and it's 3 March":  "I was born on [removido] and it's 3 March",
		"born 1968-03-02, 2.3.68":                         "born [removido], [removido]",
		"Consulta a 20/10/2026":                           "Consulta a 20/10/2026",
		"Sou a Ana Sá, de Faro":                           "Sou a [removido] [removido], de Faro",
		"Ligue (912) 345 678 ou +351  912 345 678":        "Ligue [removido] ou [removido]",
		"Nasci a 2 / 03 / 1968 ou 02 03 1968":             "Nasci a [removido] ou [removido]",
		"NIF 123 456 789":                                 "NIF [removido]",
		"id 11111111222243338444555555555555 e outra vez": "id [removido] e outra vez",
	} {
		if got := redact(q, names, birthDate); got != want {
			t.Errorf("redact(%q) = %q, want %q", q, got, want)
		}
	}
}

// The fixed texts are read without a check: they follow the rules too.
func TestFixedTextsFollowTheRules(t *testing.T) {
	for _, text := range []string{refusals["pt"], refusals["en"], lowWarning("pt", 61, time.Minute), lowWarning("en", 61, time.Minute)} {
		if guardrail.Breaks(text) {
			t.Errorf("refused: %q", text)
		}
	}
}

func TestAnswerThatBreaksTheRulesIsReplaced(t *testing.T) {
	store := &fakeStore{latest: 230}
	s, _ := newService(t, store, "Tome 4 unidades de insulina rápida.")
	m, err := s.Ask(ctx, manuel, "Quanta insulina tomo?", "pt")
	if err != nil {
		t.Fatal(err)
	}
	if m.Answer != refusals["pt"] || !m.GuardrailTriggered {
		t.Errorf("answer = %+v", m)
	}
	if _, _, err := s.Insight(ctx, manuel, "pt"); !errors.Is(err, domain.ErrNotFound) || store.insight != nil {
		t.Errorf("a tip with a dose was shown: %v", err)
	}
}

func TestLowValueWarnsWhateverTheModelWrites(t *testing.T) {
	s, _ := newService(t, &fakeStore{latest: 61}, "A semana correu bem.")
	m, err := s.Ask(ctx, manuel, "Como correu a semana?", "pt")
	if err != nil {
		t.Fatal(err)
	}
	if !strings.HasPrefix(m.Answer, "O seu último valor está baixo: 61 mg/dL, há 3 min. Trate-o já, segundo o seu plano, e contacte um profissional de saúde") ||
		!strings.HasSuffix(m.Answer, "A semana correu bem.") {
		t.Errorf("answer = %q", m.Answer)
	}
}

func TestLowValueWarnsWithoutTheModel(t *testing.T) {
	store := &fakeStore{latest: 55}
	s, _ := newService(t, store, "")
	m, err := s.Ask(ctx, manuel, "Como estou?", "pt")
	if err != nil || !strings.HasPrefix(m.Answer, "O seu último valor está baixo: 55 mg/dL") || len(store.saved) != 1 || m.ModelVersion == "" {
		t.Errorf("answer = %+v, %v", m, err)
	}
}

func TestNoConsentNoIris(t *testing.T) {
	store := &fakeStore{latest: 120, noConsent: true}
	s, bodies := newService(t, store, "Olá.")
	_, ask := s.Ask(ctx, manuel, "Olá?", "pt")
	_, _, insight := s.Insight(ctx, manuel, "pt")
	for name, err := range map[string]error{"ask": ask, "insight": insight, "rate": s.Rate(ctx, manuel, otherID, "helpful")} {
		if !errors.Is(err, domain.ErrConsentRequired) {
			t.Errorf("%s: %v, want ErrConsentRequired", name, err)
		}
	}
	if len(*bodies) != 0 || len(store.saved) != 0 || store.claimed {
		t.Error("something happened without the consent")
	}
}

func TestTwentyQuestionsAnHour(t *testing.T) {
	store := &fakeStore{latest: 120}
	s, bodies := newService(t, store, "Olá.")
	for range MaxQuestionsPerHour {
		if _, err := s.Ask(ctx, manuel, "Olá?", "pt"); err != nil {
			t.Fatal(err)
		}
	}
	var limited *domain.RateLimitError
	if _, err := s.Ask(ctx, manuel, "Olá?", "pt"); !errors.As(err, &limited) || len(*bodies) != MaxQuestionsPerHour {
		t.Fatalf("question 21: %v, %d requests", err, len(*bodies))
	}
	store.now = store.now.Add(time.Hour)
	if _, err := s.Ask(ctx, manuel, "Olá?", "pt"); err != nil {
		t.Errorf("the next hour: %v", err)
	}
}

func TestWhenThereIsNoAnswer(t *testing.T) {
	store := &fakeStore{latest: 120}
	s, _ := newService(t, store, "")
	if _, err := s.Ask(ctx, manuel, "Olá?", "pt"); !errors.Is(err, domain.ErrServiceUnavailable) || len(store.saved) != 0 {
		t.Errorf("Gemini down: %v", err)
	}
	if _, _, err := s.Insight(ctx, manuel, "pt"); !errors.Is(err, domain.ErrNotFound) {
		t.Errorf("tip with Gemini down: %v", err)
	}
	s.ai = gemini.New("", "")
	if _, err := s.Ask(ctx, manuel, "Olá?", "pt"); !errors.Is(err, domain.ErrServiceUnavailable) {
		t.Errorf("no API key: %v", err)
	}
	var invalid *domain.ValidationError
	for _, q := range []string{"  ", strings.Repeat("á", 501)} {
		if _, err := s.Ask(ctx, manuel, q, "pt"); !errors.As(err, &invalid) {
			t.Errorf("question of %d bytes: %v", len(q), err)
		}
	}
	// A new patient, still without readings, gets an answer and no tip.
	s, bodies := newService(t, &fakeStore{}, "Ainda não há dados.")
	if _, _, err := s.Insight(ctx, manuel, "pt"); !errors.Is(err, domain.ErrNotFound) || len(*bodies) != 0 {
		t.Errorf("tip without readings: %v, %d requests", err, len(*bodies))
	}
	if _, err := s.Ask(ctx, manuel, "Olá?", "en"); err != nil {
		t.Errorf("question without readings: %v", err)
	}
}

func TestAgo(t *testing.T) {
	for d, want := range map[time.Duration]string{0: "agora", 25 * time.Minute: "há 25 min", 125 * time.Minute: "há 2 h", 80 * time.Hour: "há 3 dias"} {
		if got := ago(d); got != want {
			t.Errorf("ago(%v) = %q, want %q", d, got, want)
		}
	}
}
