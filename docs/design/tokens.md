# Design Tokens & WCAG Contrast Audit

> **Canonical Source:** [`tokens.json`](./tokens.json)  
> **Target Standard:** WCAG 2.1 Level AA (`>= 4.5:1` normal text, `>= 3.0:1` large text >= 18pt bold / 24px and UI icons/borders).

---

## 1. Brand Identity & Logo Palette

Voltik's visual identity comes from the **Voltik** and **Iris** marks: a calm clinical mint-aqua transitioning diagonally (`135deg`, bottom-left to top-right) into sky blue, paired with deep clinical navy for typography and high-confidence actions.

| Token | Hex / Value | Usage |
|---|---|---|
| `brand.aqua` | `#4FCFB0` | Brand gradient start (bottom-left), Dark mode primary interactive accent |
| `brand.sky` | `#7DB9EC` | Brand gradient end (top-right), Dark mode secondary/prediction accent |
| `brand.aquaDeep` | `#1EA885` | Decorative accent / top card hairline / ambient glow stop |
| `brand.skyDeep` | `#2B8BE6` | Decorative accent / top card hairline / ambient glow stop |
| `brand.navy` | `#0B2545` | Core brand ink & Light mode primary solid button background |
| `brand.navyDeep` | `#08243A` | Foreground text placed directly on `#4FCFB0`–`#7DB9EC` surfaces |
| `brand.gradientPrimary` | `linear-gradient(135deg, #4FCFB0 0%, #7DB9EC 100%)` | App icon, Iris badge, carbohydrate estimate highlight banner, progress bars |

> [!IMPORTANT]
> **Gradient Legibility Rule:** Never place white (`#FFFFFF`) body or button text directly on `brand.gradientPrimary` (`#4FCFB0` → `#7DB9EC`). White on `#4FCFB0` yields only **1.93:1** contrast (fails WCAG AA). Always use **`#0B2545`** (`7.98:1` on `#4FCFB0`, `7.34:1` on `#7DB9EC`, AAA) or **`#08243A`** (`8.22:1`, AAA) for text on the brand gradient. White over the gradient is reserved strictly for large graphical brand marks (`voltik-logo.svg` and `iris-logo.svg`, stroke >= 46 px on a 1024 canvas).

---

## 2. Semantic Color Tokens — Light & Dark Modes

The Dark theme uses the deep slate-navy surfaces (`#0F1B24` background, `#162733` card surface, `#27394A` subtle border, `#E6EEF2` primary ink) established in the Voltik Android prototype so night-time glucose checks at 03:00 never dazzle the patient's eyes.

### 2.1 Surfaces, Text & Interactive Controls

| Semantic Token | CSS Custom Property | Light Value | Dark Value | Purpose |
|---|---|---|---|---|
| `background` | `--v-bg` | `#F2F7F8` | `#0F1B24` | Primary app / page canvas ("Mist" in light, deep slate in dark) |
| `backgroundSubtle` | `--v-bg-subtle` | `#E4ECEE` | `#0B141C` | Recessed backdrop / outer frame |
| `surface` | `--v-surface` | `#FFFFFF` | `#162733` | Standard cards, list containers, navigation bars |
| `surfaceElevated` | `--v-surface-elevated` | `#FFFFFF` | `#1D3242` | Bottom sheets, modals, secondary dark buttons |
| `surfaceMuted` | `--v-surface-muted` | `#EEF4F7` | `#13222D` | Subtle inner wells (e.g., 30-min forecast box, icon badges) |
| `border` | `--v-border` | `#DCE6EA` | `#27394A` | Hairline card, input, and list dividers |
| `borderStrong` | `--v-border-strong` | `#9CB8C4` | `#3D566C` | Emphasized input / dashed container borders |
| `textPrimary` | `--v-text-primary` | `#0B2545` | `#E6EEF2` | Headings, glucose values, primary labels |
| `textSecondary` | `--v-text-secondary` | `#3C5068` | `#B8CAD6` | Body paragraphs, descriptions, trend text |
| `textMuted` | `--v-text-muted` | `#54667A` | `#96AFC0` | Timestamps, units (`mg/dL`), helper captions |
| `interactive` | `--v-interactive` | `#0E6E62` | `#4FCFB0` | Ghost buttons, active tab icons, inline text links |
| `actionPrimaryBg` | `--v-action-primary-bg` | `#0B2545` | `#4FCFB0` | Primary CTA background |
| `actionPrimaryFg` | `--v-action-primary-fg` | `#FFFFFF` | `#08243A` | Primary CTA text & icon |
| `actionSecondaryBg` | `--v-action-secondary-bg` | `#F2F7F8` | `#1D3242` | Secondary ("Soft") button background |
| `actionSecondaryFg` | `--v-action-secondary-fg` | `#0B2545` | `#E6EEF2` | Secondary ("Soft") button text & icon |
| `focusRing` | `--v-focus-ring` | `#1F6FB2` | `#7DB9EC` | `3px` keyboard / switch-access focus outline (`2px` offset) |

### 2.2 Clinical Glucose & System Feedback Tokens

Every clinical state defines a **high-contrast foreground (`Fg`)**, a **tinted container (`Bg`)**, a **border (`Border`)**, and an **indicator dot (`Dot`)**. Status is **never** communicated by color alone (see [`accessibility.md`](./accessibility.md)).

| Clinical / Feedback State | CSS Prefix | Light (`Fg` / `Bg` / `Border`) | Dark (`Fg` / `Bg` / `Border`) | Clinical Meaning |
|---|---|---|---|---|
| **In Range** (`ok`) | `--v-glucose-ok-*` | `#146C50` / `#E3F5EE` / `#9CCDBB` | `#6CE3BE` / `#11332B` / `#1E5C4D` | Within patient target range (default `70–180 mg/dL`) |
| **High / Warning** (`warn`) | `--v-glucose-warn-*` | `#8A5300` / `#FFF1DA` / `#F0C882` | `#FFC46B` / `#38260B` / `#6B4915` | Above target (`> 180 mg/dL`) or predicted drop warning |
| **Low / Critical Risk** (`risk`) | `--v-glucose-risk-*` | `#A4251C` / `#FDE8E6` / `#F3B1AB` | `#FF9B94` / `#3B1617` / `#732A2C` | Below the patient's target, at or past the patient's critical limits (defaults `55` / `250 mg/dL`), or destructive action |
| **Stale / Offline Sensor** (`stale`) | `--v-glucose-stale-*` | `#3C5068` / `#E9EFF2` / `#C9D6DA` | `#C3D2DC` / `#1E303D` / `#334B5E` | Reading older than **10 minutes** (app display rule) or sensor disconnected (backend, after 20 minutes) |

> **Clinical limits are per patient.** `clinicalThresholds` in `tokens.json` only holds the defaults of a new patient (`defaultCriticalLowMgDl`, `defaultTargetMinMgDl`, `defaultTargetMaxMgDl`, `defaultCriticalHighMgDl`). The apps colour glucose with the limits the API returns for that patient (see [`accessibility.md` §2](./accessibility.md)). Reports use the consensus bands `54 / 70 / 180 / 250 mg/dL` instead.
| **Informational Note** (`info`) | `--v-info-*` | `#1B4468` / `#EEF6FB` / `#C4DDF0` | `#9ED0F6` / `#142B3E` / `#254B6B` | Privacy notices, clinical guidance notes, OAuth lock hint |

---

## 3. Mathematically Verified WCAG 2.1 Contrast Matrix

All contrast ratios below are computed using the official W3C WCAG 2.1 relative luminance formula $(L_1 + 0.05) / (L_2 + 0.05)$. Every text pairing passes **WCAG AA (`>= 4.5:1`)**, with primary clinical numbers achieving **WCAG AAA (`>= 7.0:1`)**.

### 3.1 Light Theme Contrast Audit

| Pairing | Foreground | Background | Ratio | WCAG Level |
|---|---|---|---|---|
| Primary text on surface | `#0B2545` | `#FFFFFF` | **15.39 : 1** | AAA |
| Primary text on app background | `#0B2545` | `#F2F7F8` | **14.24 : 1** | AAA |
| Secondary text on surface | `#3C5068` | `#FFFFFF` | **8.27 : 1** | AAA |
| Secondary text on app background | `#3C5068` | `#F2F7F8` | **7.65 : 1** | AAA |
| Muted text on surface *(upgraded from `#5D6F83`)* | `#54667A` | `#FFFFFF` | **5.90 : 1** | AA |
| Muted text on app background | `#54667A` | `#F2F7F8` | **5.46 : 1** | AA |
| Interactive teal link/ghost button on surface | `#0E6E62` | `#FFFFFF` | **6.13 : 1** | AA |
| Interactive teal link/ghost button on background | `#0E6E62` | `#F2F7F8` | **5.67 : 1** | AA |
| Primary button label (`#FFFFFF` on `#0B2545`) | `#FFFFFF` | `#0B2545` | **15.39 : 1** | AAA |
| Text on brand gradient (`#0B2545` on `#4FCFB0`..`#7DB9EC`) | `#0B2545` | `#4FCFB0` / `#7DB9EC` | **7.98 / 7.34 : 1** | AAA |
| Glucose **In Range** chip/banner *(upgraded from `#17775A`)* | `#146C50` | `#E3F5EE` | **5.64 : 1** | AA |
| Glucose **High / Warning** chip/banner | `#8A5300` | `#FFF1DA` | **5.68 : 1** | AA |
| Glucose **Low / Critical Risk** chip/banner | `#A4251C` | `#FDE8E6` | **6.25 : 1** | AA |
| Informational note banner | `#1B4468` | `#EEF6FB` | **9.27 : 1** | AAA |

### 3.2 Dark Theme Contrast Audit

| Pairing | Foreground | Background | Ratio | WCAG Level |
|---|---|---|---|---|
| Primary text on dark background | `#E6EEF2` | `#0F1B24` | **14.87 : 1** | AAA |
| Primary text on dark card surface | `#E6EEF2` | `#162733` | **13.03 : 1** | AAA |
| Secondary text on dark card surface | `#B8CAD6` | `#162733` | **9.08 : 1** | AAA |
| Muted text on dark card surface | `#96AFC0` | `#162733` | **6.70 : 1** | AA |
| Muted text on elevated dark surface | `#96AFC0` | `#1D3242` | **5.79 : 1** | AA |
| Interactive aqua link/ghost button on dark surface | `#4FCFB0` | `#162733` | **7.93 : 1** | AAA |
| Prediction / focus sky accent on dark surface | `#7DB9EC` | `#162733` | **7.30 : 1** | AAA |
| Primary dark CTA (`#08243A` on `#4FCFB0`) | `#08243A` | `#4FCFB0` | **8.22 : 1** | AAA |
| Glucose **In Range** dark chip/banner | `#6CE3BE` | `#11332B` | **8.72 : 1** | AAA |
| Glucose **High / Warning** dark chip/banner | `#FFC46B` | `#38260B` | **9.21 : 1** | AAA |
| Glucose **Low / Critical Risk** dark chip/banner | `#FF9B94` | `#3B1617` | **7.90 : 1** | AAA |
| Glucose **Stale / Disconnected** dark chip/banner | `#C3D2DC` | `#1E303D` | **8.78 : 1** | AAA |
| Informational dark note banner | `#9ED0F6` | `#142B3E` | **8.86 : 1** | AAA |

---

## 4. Typography Scale

- **Display & Numeric Font:** **`Manrope`** (`600 SemiBold`, `700 Bold`, `800 ExtraBold`). Numeric displays (`glucoseHero`, `kpiValue`) MUST enable `font-variant-numeric: tabular-nums` (Web) / `fontFeatureSettings = "tnum"` (Compose) so live readings never jitter horizontally.
- **Body & Clinical Copy Font:** **`Atkinson Hyperlegible`** (`400 Regular`, `700 Bold`), designed by the Braille Institute specifically to disambiguate `0/O`, `1/l/I`, and `6/8/9` for low-vision and older readers.

| Role | Family | Weight | Size (`px` / `sp`) | Line Height | Letter Spacing | Typical Usage |
|---|---|---|---|---|---|---|
| `glucoseHero` | Manrope | 800 | `72` | `1.00` | `-0.03em` | Live `mg/dL` hero gauge readout |
| `displayHero` | Manrope | 800 | `44` (Web) / `40` (Mobile) | `1.15` | `-0.02em` | Public landing page hero headline |
| `h1` | Manrope | 800 | `28` | `1.22` | `-0.015em` | Screen top-bar title (`Olá, Manuel`, `Diário`) |
| `h2` | Manrope | 800 | `22` | `1.28` | `-0.01em` | Modal sheet title, landing section header |
| `h3` | Manrope | 800 | `19` | `1.32` | `-0.005em` | Card header, section sub-header |
| `kpiValue` | Manrope | 800 | `26` | `1.15` | `-0.01em` | TIR %, average glucose, carb estimate |
| `buttonLg` | Manrope | 700 | `18` | `1.20` | `0` | Primary & full-width buttons (`56 dp/px` height) |
| `buttonMd` | Manrope | 700 | `16` | `1.20` | `0` | Compact secondary/inline actions (`48 dp/px` height) |
| `bodyLg` | Atkinson Hyperlegible | 400 | `18` | `1.50` | `0` | Alert sheet instructions, landing lead copy, input text |
| `bodyStrong` | Atkinson Hyperlegible | 700 | `17` | `1.40` | `0` | List row primary title, emphasized clinical guidance |
| `bodyMd` | Atkinson Hyperlegible | 400 | `16` | `1.50` | `0` | Default body text, Iris messages, report paragraphs |
| `label` | Atkinson Hyperlegible | 700 | `15` | `1.35` | `0` | Status chips, segmented tab buttons, form labels |
| `caption` | Atkinson Hyperlegible | 400 | `14` | `1.35` | `0` | Timestamps, secondary metadata, chart axes |

---

## 5. Spacing, Corner Radius & Elevation

### 5.1 Spacing Grid (4-pt base)

| Token | Value (`dp` / `px`) | Usage |
|---|---|---|
| `space.1` | `4` | Tight inline icon/badge micro-gap, segmented bar padding |
| `space.2` | `8` | Chip internal gap, compact button group gap |
| `space.3` | `12` | Vertical gap between stacked cards, icon-to-text gap |
| `space.4` | `16` | Standard card inner padding (compact), list row horizontal padding |
| `space.5` | `20` | Mobile screen horizontal margin (`pad`), standard card padding |
| `space.6` | `24` | Section vertical separation, modal padding |
| `space.8` | `32` | Desktop container padding, login card padding |
| `space.12` | `48` | Minimum touch target dimension, landing section spacing |
| `space.14` | `56` | Primary button height, text input height |

### 5.2 Corner Radii

| Token | Value (`dp` / `px`) | Usage |
|---|---|---|
| `radius.xs` | `8` | Focus outline, small inline code/tag elements |
| `radius.sm` | `12` | Compact buttons, icon wells, inner list items |
| `radius.md` | `16` | Primary buttons, inputs, KPI tiles, informational notes |
| `radius.lg` | `22` | Standard cards, grouped list containers, tables |
| `radius.hero` | `28` | Glucose hero card, bottom sheets, login card |
| `radius.pill` | `9999` | Status chips, top floating navbar, circular avatars |

### 5.3 Elevation Strategy

Voltik relies primarily on **1 dp/px crisp borders (`--v-border`)** rather than heavy drop shadows so cards remain sharply defined for users with reduced contrast sensitivity:
- **Standard Card:** `1px solid var(--v-border)` (`0 dp` tonal shadow on mobile; subtle `0 4px 20px rgba(11, 37, 69, 0.04)` on web).
- **Elevated Sheet / Modal:** `0 20px 48px rgba(11, 37, 69, 0.16)` in Light mode; `1px solid #3D566C` + `0 20px 48px rgba(0, 0, 0, 0.45)` in Dark mode.
