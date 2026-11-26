# Voltik Design System

Official design language, visual tokens, accessibility rules, component contracts, and vector brand assets shared across the **Voltik Android app** (`apps/android/`) and **Voltik Web Portal & Landing Page** (`apps/web/`).

Voltik serves everyone from active industrial workers (construction, metalworking, logistics) to older adults (80+) managing Type 1 or Type 2 diabetes and their caregivers and clinicians. Every token and component prioritizes **instant clinical legibility, calm visual hierarchy, and strict WCAG 2.1 AA compliance** in both Light and Dark modes.

---

## Directory Structure

| File / Folder | Purpose |
|---|---|
| [`tokens.json`](./tokens.json) | Canonical machine-readable token source (colors, typography, spacing, radii, touch targets, clinical thresholds). |
| [`tokens.md`](./tokens.md) | Complete token reference, CSS Custom Property / Jetpack Compose mappings, and audited **WCAG 2.1 AA contrast tables**. |
| [`accessibility.md`](./accessibility.md) | Mandatory accessibility and clinical safety rules (touch targets ≥ 48 dp/px, triple-coded status, 10-minute stale rule, TalkBack & ARIA, 200% font scaling). |
| [`components.md`](./components.md) | Functional and visual specification of the 7 core Voltik components (`Button`, `Card`, `CurrentGlucose`, `AlertBanner`, `ListRow`, `EmptyState`, `ErrorState`). |
| [`assets/voltik-logo.svg`](./assets/voltik-logo.svg) | Primary Voltik app/brand badge (white `V` + dot over `#4FCFB0` → `#7DB9EC` squircle gradient, `1024×1024`). |
| [`assets/voltik-mark.svg`](./assets/voltik-mark.svg) | Standalone Voltik `V` + dot mark in brand gradient on a transparent background (`1024×1024`). |
| [`assets/voltik-mark-white.svg`](./assets/voltik-mark-white.svg) | Standalone pure-white (`#FFFFFF`) Voltik `V` + dot mark on a transparent background (Android Adaptive Icon foreground, monochrome layer, notification status bar icon, dark/gradient banners). |
| [`assets/iris-logo.svg`](./assets/iris-logo.svg) | Primary Iris AI assistant circular avatar badge (white open ring + node dot on `#4FCFB0` → `#7DB9EC` gradient, `1024×1024`). |
| [`assets/iris-ring.svg`](./assets/iris-ring.svg) | Standalone Iris open ring + node dot in brand gradient on a transparent background (`1024×1024`). |
| [`assets/iris-ring-white.svg`](./assets/iris-ring-white.svg) | Standalone pure-white (`#FFFFFF`) Iris open ring + node dot on a transparent background (dark/navy badges and notification icons). |

---

## Downstream Consumers

- **Android (`apps/android/` — DVT-80):**
  - Maps [`tokens.json`](./tokens.json) into `ui/theme/` (`Color.kt`, `Type.kt`, `Shape.kt`, `Spacing.kt`, `Theme.kt`) and implements the 7 core components in `ui/components/`.
  - Generates the Android Adaptive Icon (`res/mipmap-anydpi-v26/`) from [`assets/voltik-logo.svg`](./assets/voltik-logo.svg) within the 66/108 dp safe zone, plus a monochrome layer for Android 13+ themed icons.
- **Web (`apps/web/` — DVT-80 Landing Page & DVT-83 Portal):**
  - Maps [`tokens.json`](./tokens.json) into `apps/web/src/styles/tokens.css` using CSS custom properties (`:root` for Light and `[data-theme="dark"]` / `prefers-color-scheme: dark` for Dark) with zero heavy CSS frameworks.
  - Uses [`assets/`](./assets/) for brand marks, Iris avatars, favicons, and PWA icons.
