# Core Component Specifications

> **Scope (`DVT-80` Part A):** Specification for the 7 foundational components shared by **Android Jetpack Compose** (`apps/android/.../ui/components/`) and **Web React** (`apps/web/src/components/`).  
> **Token Reference:** [`tokens.json`](./tokens.json) & [`tokens.md`](./tokens.md) · **Accessibility Rules:** [`accessibility.md`](./accessibility.md)

---

## Overview of the 7 Core Components

| # | Component | Android Compose Name | Web React Name | Primary Role |
|---|---|---|---|---|
| 1 | **Button** | `VoltikButton` | `<Button />` | Primary, secondary ("soft"), danger, ghost, and OAuth provider actions (`>= 48 dp/px`). |
| 2 | **Card** | `VoltikCard` | `<Card />` | Bordered surface container for clinical widgets, KPIs, Iris insights, and B2B/B2C highlights. |
| 3 | **CurrentGlucose** | `CurrentGlucoseCard` | `<CurrentGlucose />` | Hero glucose readout (`mg/dL`), arc gauge, directional trend arrow, triple-coded status chip, and 10-min stale state. |
| 4 | **AlertBanner** | `AlertBanner` | `<AlertBanner />` | High-visibility banner for predicted hypoglycemia, high/low readings, offline mode, and informational privacy notes. |
| 5 | **ListRow** | `VoltikListRow` | `<ListRow />` | Accessible `>= 64 dp/px` row for diary entries, historical readings, reports, settings, and patient lists. |
| 6 | **EmptyState** | `EmptyState` | `<EmptyState />` | Calm placeholder when a list/day has no meals, alerts, caregivers, or search matches yet, with optional CTA. |
| 7 | **ErrorState** | `ErrorState` | `<ErrorState />` | Non-blaming clinical/network error view with plain-Portuguese explanation and retry action. |

---

## 1. `Button` (`VoltikButton` / `<Button />`)

### Variants & Token Mapping

| Variant | Background (Light / Dark) | Foreground (Light / Dark) | Border (Light / Dark) | Usage |
|---|---|---|---|---|
| `primary` | `#0B2545` / `#4FCFB0` | `#FFFFFF` / `#08243A` | None | Main screen action (max 1 primary emphasis per view/card). |
| `secondary` (`soft`) | `#F2F7F8` / `#1D3242` | `#0B2545` / `#E6EEF2` | `1px #DCE6EA` / `1px #27394A` | Supporting actions (`"Ver detalhes"`, `"Exportar PDF"`, `"Terminar sessão"`). |
| `oauth` | `#FFFFFF` / `#162733` | `#0B2545` / `#E6EEF2` | `1.5px #DCE6EA` / `1.5px #3D566C` | External identity sign-in (`"Entrar com Google"`, `"Continuar com Google"`). |
| `danger` | `#FDE8E6` / `#3B1617` | `#A4251C` / `#FF9B94` | `1px #F3B1AB` / `1px #732A2C` | Destructive actions (`"Eliminar conta"`, `"Retirar acesso"`, `"Revogar"`). |
| `ghost` | `transparent` | `#0E6E62` / `#4FCFB0` | None | Low-emphasis inline card actions (`"Ver diário"`, `"Falar com a Iris"`). |

### Sizes & States
- **Sizes:**
  - `lg` (default): `min-height: 56 dp/px`, horizontal padding `22 dp/px`, `radius.md` (`16`), `typography.buttonLg` (`18 sp/px` Manrope Bold), icon size `22 dp/px`, gap `10 dp/px`.
  - `md` (compact): `min-height: 48 dp/px` *(never below 48!)*, horizontal padding `16 dp/px`, `radius.sm` (`12`), `typography.buttonMd` (`16 sp/px` Manrope Bold), icon size `20 dp/px`, gap `8 dp/px`.
- **Layout:** Optional `fullWidth: Boolean` (`width: 100%` / `Modifier.fillMaxWidth()`). Text wraps cleanly if scaled to 200%.
- **Interactive States:**
  - *Hover / Pressed:* Subtle background shift (`actionPrimaryHoverBg`) and `0.99` scale feedback (disabled under reduced motion).
  - *Focus:* `3px` `--v-focus-ring` with `2px` offset.
  - *Loading:* Replaces leading icon with an indeterminate `20 dp/px` spinner matching foreground color, keeps label visible (or `"A processar…"`), disables duplicate clicks (`aria-busy="true"`).
  - *Disabled:* `opacity: 0.48`, pointer events disabled (`disabled` attribute / `enabled = false`).

---

## 2. `Card` (`VoltikCard` / `<Card />`)

### Variants
- `standard` (default): `--v-surface` background, `1px solid var(--v-border)`, `radius.lg` (`22 dp/px`), padding `20 dp/px` (`18–22 dp/px`).
- `hero`: `--v-surface` background, `1px solid var(--v-border)`, `radius.hero` (`28 dp/px`), padding `24 dp/px`, optional `3px` top brand gradient accent bar on web marketing/hero cards.
- `muted`: `--v-surface-muted` background, no border (or `1px solid var(--v-border)`), `radius.md` (`16 dp/px`), padding `14–16 dp/px` (used for inner forecast boxes and KPI sub-blocks).

### Behavior & Accessibility
- If `onClick` is supplied, the entire card acts as a single semantic button (`role="button"` or `<button>` / Compose `Surface(onClick = ...)`), enforces `min-height: 64 dp/px`, shows hover/ripple feedback, and displays `:focus-visible` outline.
- Optional header slot (`title` in `typography.h3` + trailing action slot such as a `ghost` `md` button).

---

## 3. `CurrentGlucose` (`CurrentGlucoseCard` / `<CurrentGlucose />`)

The signature clinical centerpiece of Voltik, displaying the patient's real-time interstitial glucose reading, trend vector, clinical status chip, and optional 30-minute forecast summary (the DVT-81 model, not Iris).

### Props / Parameters

| Parameter | Type | Description |
|---|---|---|
| `valueMgDl` | `Int?` | Glucose value in `mg/dL` (e.g., `112`). `null` when no reading has ever been received. |
| `trend` | `GlucoseTrend` | `RISING_FAST` (`↑↑`), `RISING` (`↑`), `RISING_SLOW` (`↗`), `STEADY` (`→`), `FALLING_SLOW` (`↘`), `FALLING` (`↓`), `FALLING_FAST` (`↓↓`). |
| `status` | `GlucoseStatus` | `IN_RANGE` (`ok`), `HIGH` (`warn`), `LOW` (`risk`), `CRITICAL_LOW` (`risk`), `STALE` (`stale`). Worked out from **the patient's own limits** returned by the API, never from the `tokens.json` defaults. |
| `minutesAgo` | `Int` | Minutes elapsed since `measured_at`. **If `minutesAgo > 10` (or `valueMgDl == null`), component automatically forces `STALE` display rules!** |
| `targetRange` | `IntRange` | The patient's target range from the API (`70..180` for a new patient), displayed as secondary pill `"Intervalo 70–180 mg/dL"`. |
| `predictedMgDl` | `Int?` | Optional 30-minute forecast (e.g., `"Daqui a 30 min: cerca de 98 mg/dL"`), always labelled as experimental (`"Previsão experimental"`, SRS RNF07). |

### Visual Anatomy & Safety Rules
1. **Circular Arc Gauge (`236 × 236 dp/px`):**
   - Background track: `16 dp/px` stroke using `--v-border` / `#EEF3F5` (Light) or `#213342` (Dark).
   - Active arc:
     - `IN_RANGE`: `brand.gradientPrimary` (`#4FCFB0` → `#7DB9EC`)
     - `HIGH`: `glucose.highDot` (`#E0A020` Light / `#FFB03A` Dark)
     - `LOW` / `CRITICAL_LOW`: `glucose.lowDot` (`#D9534F` Light / `#FF6B63` Dark)
     - `STALE` (`minutesAgo > 10`): dashed neutral stroke (`glucose.staleBorder`), never green!
2. **Center Numeric Readout:**
   - Value in `typography.glucoseHero` (`72 sp/px` Manrope ExtraBold, `tabular-nums`), `--v-text-primary` (or `--v-text-muted` when `STALE`, `"—"` when `null`).
   - Unit label `"mg/dL"` in `16 sp/px` `--v-text-muted`.
   - Trend row: `18 dp/px` directional arrow icon + plain-Portuguese trend phrase:
     - `RISING_FAST`: `"a subir depressa"` · `RISING`: `"a subir"` · `RISING_SLOW`: `"a subir devagar"`
     - `STEADY`: `"estável"`
     - `FALLING_SLOW`: `"a descer devagar"` · `FALLING`: `"a descer"` · `FALLING_FAST`: `"a descer depressa"`
3. **Triple-Coded Status Chip (`radius.pill`):**
   - Renders icon + bold Portuguese label (`"Tudo bem"`, `"Atenção · Valor alto"`, `"Risco · Valor baixo"`, or `"Dados desatualizados · há X min"`).
4. **Screen Reader Merging:**
   - Merges the gauge, value, unit, trend, timestamp, and status chip into one single coherent announcement (see [`accessibility.md` §5.1](./accessibility.md)).

---

## 4. `AlertBanner` (`AlertBanner` / `<AlertBanner />`)

Used for clinical alerts (predicted drop in 25–30 min, active low/high), offline sync reassurance, and privacy/clinical notes.

### Variants

| Severity | Container / Text / Border Tokens | Default Icon | Live Region |
|---|---|---|---|
| `critical` (`low` / urgent) | `--v-glucose-risk-bg` / `-fg` / `-border` | Warning triangle (`warn`) | `assertive` (`role="alert"`) |
| `warning` (`high` / predicted drop) | `--v-glucose-warn-bg` / `-fg` / `-border` | Warning triangle (`warn`) | `polite` (`role="status"`) |
| `success` (`resolved` / `inRange`) | `--v-glucose-ok-bg` / `-fg` / `-border` | Checkmark (`check`) | `polite` |
| `info` (clinical / privacy note) | `--v-info-bg` / `-fg` / `-border` | Shield / Info / Lock | Static or `polite` |
| `offline` (no internet strip) | `--v-offline-bg` / `-fg` | Wi-Fi Off (`wifioff`) | `polite` (`role="status"`) |

### Anatomy
- Horizontal flex/row layout (`radius.md` `16 dp/px`, padding `14–16 dp/px`, `1px` semantic border) with:
  1. Leading `24 dp/px` non-shrinking semantic icon;
  2. Bold `title` (`17 sp/px`) + clear actionable `message` (`16 sp/px`) + optional timestamp/queue count (e.g., `"14 leituras guardadas no telemóvel"`);
  3. Optional trailing/bottom action button (`min-height: 48 dp/px`, e.g., `"Vi o alerta"` or `"Ver detalhes"`).

---

## 5. `ListRow` (`VoltikListRow` / `<ListRow />`)

Standardized row item used inside grouped rounded list containers (`radius.lg`) for meals, glucose history logs, reports, settings items, emergency contacts, and clinician patient lists.

### Anatomy & Sizing
- **Minimum Height:** **`64 dp/px`** (comfortably exceeds `48 dp` minimum touch target), padding `14 dp/px` vertical × `16 dp/px` horizontal, separated by `1px solid var(--v-border)` hairline (omitted on last item).
- **Slots:**
  1. `leading` (optional): `44 × 44 dp/px` rounded icon badge (`radius.sm`, `--v-surface-muted`), circular avatar, or status dot.
  2. `content` (required, `weight(1f)` / `flex: 1`):
     - `title`: `17 sp/px` bold (`--v-text-primary`)
     - `subtitle` (optional): `15 sp/px` (`--v-text-muted`)
  3. `trailing` (optional): right-aligned metric (`18 sp/px` Manrope ExtraBold `tabular-nums`, e.g., `"65 g"` or `"112 mg/dL"`), status chip, `Switch`, or secondary action button (`>= 48 dp`).
  4. `chevron` (automatic when interactive `onClick != null` and no custom trailing control overrides it): `20 dp/px` right chevron (`--v-text-muted`).
- **Responsive Wrapping:** When trailing action buttons are present on narrow viewports or large font scales, trailing actions wrap cleanly onto a second row aligned to the end with `8 dp/px` gap (matching `opts.below` in the Android prototype).

---

## 6. `EmptyState` (`EmptyState` / `<EmptyState />`)

Displayed when a collection is legitimately empty (e.g., no meals logged yet today, no caregivers invited yet, no search results for a dish name).

### Anatomy
- Centered vertical layout inside a `Card` or section container (`padding: 32 dp/px 24 dp/px`, `gap: 12 dp/px`):
  1. **Icon Badge:** `56 × 56 dp/px` rounded circle/squircle (`--v-surface-muted` background, `--v-interactive` `26 dp/px` icon, `aria-hidden="true"`).
  2. **Title:** `typography.h3` (`19 sp/px` Manrope ExtraBold, `--v-text-primary`), concise and reassuring (e.g., `"Ainda não tem cuidadores"`).
  3. **Description:** `typography.bodyMd` (`16 sp/px` Atkinson Hyperlegible, `--v-text-secondary`, max width `36ch`), explaining what will appear here or how to begin (e.g., `"Convide um familiar de confiança para receber alertas de segurança."`).
  4. **Optional Action:** `Button` (`primary` or `secondary`, `min-height: 48 dp/px`, e.g., `"Convidar cuidador"`).

---

## 7. `ErrorState` (`ErrorState` / `<ErrorState />`)

Displayed when a network request, sync operation, or screen load fails and no cached data can satisfy the view.

### Anatomy & Tone
- **Tone Rule:** Calm, human, never technical stack traces or HTTP codes in patient-facing copy (e.g., *"Não foi possível carregar o histórico agora. Verifique a ligação e tente novamente."*). If offline sensor monitoring is still active, explicitly reassure the patient that local Bluetooth alarms remain active.
- **Structure:** Centered or banner-card layout (`padding: 28 dp/px 22 dp/px`, `1px solid var(--v-glucose-risk-border)` subtle accent or standard card border):
  1. **Alert Icon Badge:** `56 × 56 dp/px` rounded badge (`--v-glucose-risk-bg` background, `--v-glucose-risk-fg` warning icon).
  2. **Title:** `typography.h3` (`19 sp/px`, `--v-text-primary`).
  3. **Description:** `typography.bodyMd` (`16 sp/px`, `--v-text-secondary`).
  4. **Retry CTA:** `Button` (`primary` or `secondary`, `min-height: 48 dp/px`, leading refresh/retry icon + `"Tentar novamente"`).
