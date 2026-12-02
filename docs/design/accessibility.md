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
| **Low / Critical** (below the patient's target, or at/below their critical low) | `glucose.low` | Alert triangle (`warn`) | `"Risco"` / `"Valor baixo"` | Bold action step, in the backend's wording and with no quantities (`"Siga o seu plano para hipoglicemia e volte a medir dentro de 15 minutos."`) |
| **Stale / Disconnected** (`> 10 min`, see §2.1) | `glucose.stale` | Sensor/Clock (`wifioff` / `sensor`) | `"Dados desatualizados"` / `"Sem leitura recente"` | Timestamp of last valid reading (`"há 14 min"`) |

The limits in this table are **the patient's own**, read from the API (`patients.target_min_mg_dl`, `target_max_mg_dl`, `critical_low_mg_dl`, `critical_high_mg_dl`). The values in `tokens.json` (`70–180`, `55`, `250`) are only the defaults of a new patient.

---

## 2. Mandatory Clinical UI Safety Rules

1. **10-Minute Stale Data Rule:** If the latest glucose reading is older than **10 minutes**, `CurrentGlucose` **MUST NOT** render the green `"Tudo bem"` state or a saturated gradient gauge. It must switch to the `stale` visual state, display `"Dados desatualizados"` alongside how many minutes ago the reading was captured, and announce the stale status to screen readers.
   - *Two different things:* this is a display rule of the apps (`staleReadingMinutes: 10`). It is **not** the backend's sensor disconnection: a CGM sensor with no data for **20 minutes** (`SensorSilence`) is marked disconnected and raises a `sensor_disconnected` alert (SRS UC092), and from then on the app shows `"Sem dados recentes"` with the sensor state (SRS, current glucose view, A1).
2. **Critical Limits Are Per Patient, and Their Alerts Can't Be Muted:** Every patient has their own target range and critical limits (`patients.target_min/max_mg_dl` and `critical_low/high_mg_dl`; defaults `70–180`, `55` and `250 mg/dL`), editable by the patient (UC049) within the database rule `critical_low < target_min < target_max < critical_high`. The backend raises the critical alerts at those limits, and they can never be muted in app settings.
   - The apps **must colour glucose with the limits the API returns** for that patient, never with constants. The `default*` values in `tokens.json` are only for screens with no patient yet (onboarding, mockups).
   - Reports and statistics are different: they use the **fixed bands of the international consensus**, `54`, `70`, `180` and `250 mg/dL` (contract 0.3.1), so they compare across patients.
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
