# Accessibility & Clinical Safety Guidelines

> **Compliance Target:** WCAG 2.1 Level AA · EN 301 549 · Android Accessibility & Web WAI-ARIA 1.2  
> **Lighthouse Target:** Accessibility score **>= 90** on all public and authenticated web views.

Voltik is used by people with Type 1 and Type 2 diabetes across all ages—including older adults (80+) with diabetic retinopathy, presbyopia, reduced contrast sensitivity, or tremor, and industrial workers checking their phone mid-shift with one hand. Accessibility is a **clinical safety requirement**, never a cosmetic polish step.

---

## 1. Never Color Alone (Triple-Coded Clinical Status)

Roughly 8% of men have red-green color vision deficiency, and bright outdoor sunlight washes out pastel tints. Every glucose reading, alert, and sensor state **MUST** combine **three independent cues**:

1. **Color token** (`ok` emerald, `warn` amber, `risk` crimson, `stale` slate)
2. **Distinct iconography + directional arrow** (checkmark, warning triangle, critical alert icon, Bluetooth/clock icon, plus trend arrow `↑`, `↗`, `→`, `↘`, `↓`)
3. **Explicit text label in plain language** (e.g., `"No intervalo"`, `"Atenção · Alta"`, `"Risco · Baixa"`, `"Dados desatualizados"`)

| State | Color Token | Required Icon | Required Text Label (PT) | Trend / Action Cue |
|---|---|---|---|---|
| **In Range** (`70–180 mg/dL`) | `glucose.inRange` | Checkmark (`check`) | `"Tudo bem"` / `"No intervalo"` | Trend arrow + plain text (`"estável"`, `"a descer devagar"`) |
| **High / Predicted Drop** | `glucose.high` | Warning triangle (`warn`) | `"Atenção"` / `"Valor alto"` / `"Risco de descida"` | Trend arrow + actionable instruction |
| **Critical / Hypoglycemia** (`< 70` or `< 55 mg/dL`) | `glucose.low` | Alert triangle (`warn`) | `"Risco"` / `"Valor baixo"` | Bold action step (`"Faça uma pausa e coma 15 g de hidratos"`) |
| **Stale / Disconnected** (`> 10 min`) | `glucose.stale` | Sensor/Clock (`wifioff` / `sensor`) | `"Dados desatualizados"` / `"Sem leitura recente"` | Timestamp of last valid reading (`"há 14 min"`) |

---

## 2. Mandatory Clinical UI Safety Rules

1. **10-Minute Stale Data Rule:** If the latest glucose reading is older than **10 minutes**, `CurrentGlucose` **MUST NOT** render the green `"Tudo bem"` state or a saturated gradient gauge. It must switch to the `stale` visual state, display `"Dados desatualizados"` alongside how many minutes ago the reading was captured, and announce the stale status to screen readers.
2. **Non-Dismissible Critical Thresholds:** Personal target ranges (default `70–180 mg/dL`) are configurable by the patient/clinician, but urgent clinical thresholds (**`< 55 mg/dL`** severe hypoglycemia and **`> 250 mg/dL`** severe hyperglycemia) are fixed safety rails and can never be muted in app settings.
3. **Iris Non-Prescriptive Boundary:** Whenever Iris insights or reports are rendered, UI copy must preserve consultative framing and never display automated insulin unit dosing instructions; medical disclaimer copy (*"A Voltik não é um dispositivo médico"*) must appear in the public Landing Page footer and in app Settings.
4. **Offline-First Transparency:** When network connectivity is lost, show a persistent non-blocking status banner (`"Sem rede · Os alertas e as leituras continuam ativos"`) rather than blocking the screen with a fatal error modal.

---

## 3. Touch Targets & Motor Accessibility

- **Minimum Touch Target:** Every interactive control (buttons, icon buttons, segmented tabs, checkboxes, switches, list rows, chip filters, stepper `−`/`+` controls) **MUST** have a hit area of at least **`48 × 48 dp`** on Android and **`48 × 48 px`** on Web.
  - *Prototype Upgrade:* Secondary buttons (`44px`), segmented controls (`46px`), and meal confirmation pills (`40px`) from the early HTML prototype are standardized to **`min-height: 48px` / `48.dp`** in production.
- **Primary Action Sizing:** Primary CTAs and text inputs use **`56 dp` / `56 px`** height, and quantity steppers (`−` / `+`) use **`60 × 60 dp`** buttons so users experiencing hypoglycemic shakiness can tap reliably without mis-clicking.
- **Minimum Target Separation:** Adjacent interactive controls must maintain at least **`8 dp` / `8 px`** of gap between hit bounds (especially destructive actions like `"Remover"` or `"Revogar"` next to `"Subir"`).

---

## 4. Typography & Dynamic Font Scaling (Up to 200%)

- **Minimum Font Sizes:**
  - Body copy & inputs: **`16 sp` / `16 px`** (`1rem`) minimum (`18 px` preferred on primary flows and inputs to prevent iOS/mobile browser auto-zoom).
  - Secondary captions / timestamps: **`14 sp` / `14 px`** (`0.875rem`) minimum.
  - Bottom navigation bar labels: **`13 sp` / `13 px`** bold minimum, paired with a `24 dp` icon.
- **Relative Units Only:**
  - **Web:** Always size typography in `rem` (never locked `px` that ignores browser root font-size settings) and container heights with `min-height` (never fixed `height` that clips wrapped text at `200%` zoom).
  - **Android Compose:** Always size text in `sp` (`TextUnit`). Layouts around `CurrentGlucose`, `Card`, `AlertBanner`, and `ListRow` must use `wrapContentHeight()` / `FlowRow` so when a user sets Android system font size to **200%**, buttons and rows wrap cleanly into multiple lines instead of truncating critical clinical numbers with `...`.

---

## 5. Screen Readers (Android TalkBack & Web ARIA)

### 5.1 Live Glucose & Trend Announcements
A visual layout splits `"112"`, `"mg/dL"`, `"↘"`, and `"Tudo bem"` across separate text/icon nodes. Without grouping, TalkBack reads four fragmented items.
- **Android Compose:** Apply `Modifier.semantics(mergeDescendants = true) { contentDescription = "Glicemia atual: 112 miligramas por decilitro, a descer devagar. Estado: Tudo bem, dentro do intervalo 70 a 180." }`.
- **Web React:** Group inside a container or provide a concise `aria-label` on the readout region while marking decorative SVG icons `aria-hidden="true"`.

### 5.2 Alert Announcements
- **Web:** Critical `AlertBanner` and emergency modal sheets use `role="alert"` (or `aria-live="assertive"` for urgent hypoglycemia alerts, `aria-live="polite"` for sync/offline status banners and dynamic carb estimates). Modal dialogs must trap focus (`aria-modal="true"`, `aria-labelledby`), support `Escape` to close non-critical sheets, and restore focus to the trigger button on close.
- **Android Compose:** Critical alert banners declare `liveRegion = LiveRegionMode.Assertive` in `Modifier.semantics` so TalkBack announces predicted lows immediately.

### 5.3 Decorative vs Semantic Graphics
- Brand marks in headers where `"Voltik"` text is already adjacent must have `aria-hidden="true"` / `contentDescription = null` to avoid redundant *"Voltik logo, Voltik"* speech.
- Standalone icon buttons (notification bell, back button, add `+` meal button, send message button) **MUST** provide explicit Portuguese labels (e.g., `"Adicionar ao pequeno-almoço"`, `"Notificações"`, `"Voltar"`).

---

## 6. Keyboard Navigation & Motion Sensitivity

- **Visible Focus Ring:** Every focusable web element must display a high-contrast focus ring on `:focus-visible`: `outline: 3px solid var(--v-focus-ring); outline-offset: 2px;` (`#1F6FB2` in Light mode, `#7DB9EC` in Dark mode — both exceed `3:1` non-text contrast against their backgrounds). Never write `outline: none` without a replacement `:focus-visible` indicator.
- **Logical Tab Order:** Landmarks (`<header>`, `<nav>`, `<main>`, `<footer>`) and heading hierarchy (`<h1>` → `<h2>` → `<h3>` without skipped levels) are mandatory on the Landing Page and Web Portal, including a `"Saltar para o conteúdo principal"` skip-link on web pages.
- **Reduced Motion (`prefers-reduced-motion` & Animator Scale):**
  - Any pulsing dot (Iris online indicator), smooth scroll, or sheet slide transition must respect `@media (prefers-reduced-motion: reduce)` on Web (collapsing animations to instant state changes) and Android system animator scale settings. Flashing or strobing elements are strictly prohibited.
