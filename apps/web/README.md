# Voltik web

Public landing page (DVT-80) and, later, the portal for patients, caregivers and clinicians (DVT-83).

React 19 + Vite + TypeScript, React Router. Styles are plain CSS on top of the design tokens.

## Run it

```bash
cd apps/web
npm ci
npm run dev        # http://localhost:5173
```

`/v1` is proxied to the Prism mock on `localhost:4010` (see `api/README.md`).
Set `VOLTIK_API_PROXY=https://voltik-cgm-staging.duckdns.org` to use staging instead.

## Checks (same commands as CI in voltik-infra `deploy_config.json`)

```bash
npx tsc --noEmit
npm run lint
npm test -- --run
npm run build
```

## Design tokens

`src/styles/tokens.css` is generated from `docs/design/tokens.json` by `npm run tokens`
(`dev` and `build` run it first). Never edit it by hand. It is committed because the
Docker build only sees `apps/web`; a unit test fails if the committed copy is stale.

## Languages

The site is in Portuguese (Portugal, the default) and English. The header has a
language menu next to the theme toggle; the choice is saved in the browser
(`voltik-locale`) and applied as `<html lang>` before the first paint (`index.html`).

Each page keeps its texts next to it as `const pt = {...}` and `const en: typeof pt = {...}`,
read with `useCopy(copy)` (`src/features/i18n`). The type makes a missing English text
a compile error, and `i18n.test.tsx` renders every route in English and fails if any
Portuguese is left or if the two versions differ in structure. To change a text, change
it in both objects.

## Messages and teleconsultations (DVT-89), waiting for the portal

`src/features/telemedicine/` has the pages of the patient and of the clinician, tested but
on no route: they need someone signed in, and the session comes with DVT-83. There, the
portal has to:

1. Make `request`, a `fetch` that adds the session token to `/v1/...`, once per session. Keep
   the same function between renders (outside the component, or in `useCallback`): the pages
   load everything again when it changes.

   ```ts
   const request: TelemedicineRequest = (path, init) =>
     fetch(path, { ...init, headers: { ...init?.headers, Authorization: `Bearer ${token}` } });
   ```

2. Add the routes to `src/router.tsx`, inside the layout of each profile:

   | Profile | Page | Component |
   |---|---|---|
   | Patient | Médico (consultations and messages) | `<PatientDoctor request={request} />` |
   | Clinician | Consultas | `<ClinicianAgenda request={request} />` |
   | Clinician | Mensagens | `<Messages request={request} side="professional" />` |

3. Handle the 401 in `request` (sign in again), as for the rest of the portal: here it is
   only shown as "it could not be updated".

Each page brings its own `<h1>` and adapts to the width the portal leaves it (container
queries), up to 78rem: on a narrow screen the open conversation or consultation takes the
whole page. Do not put it inside a narrower `max-width` column.

What each page already does: new messages every 10 seconds while a conversation is open
(nothing while the browser tab is hidden), the video link as soon as the room opens, and
the hours of mainland Portugal wherever the browser is. The patient attaches reports that
already exist on the server; making them belongs to the reports page of DVT-83. A clinician
opening a page is a recorded read of the patient's data (ADR 0013), so mount it only
when the person goes there, never to count unread messages in the background. For the same
reason the agenda only asks for the day or the week on screen, and a clinician's conversation
only opens when they choose it.

### The look, for the rest of the portal

These pages take the language of the Android app to a large screen. To keep the portal as
one product, the other pages can start from the same pieces:

- **The ring** (`Ring.tsx`), the app's glucose gauge. Here it closes as the consultation gets
  nearer and is whole when the room opens. One per view, and always with text beside it that
  says the same.
- **Few boxes.** Content sits on the page background; each view has at most one raised surface
  (`.tele__sheet`), for what is open. One large sentence says what matters now.
- **Round shapes**: buttons and segmented controls are pills, icon buttons are circles.
- **The brand gradient is for one thing at a time**: the ring, and the way into the video room.
  Other main buttons use `--v-action-primary-bg`.
- **Motion answers what the person did.** `smoothly()` (`motion.ts`) changes view in one
  movement, and the ring travels from one page to the next. Only an open room moves by itself.
  Everything stops with `prefers-reduced-motion`.

They were designed under a bar at the top (logo, a pill with the sections, the person's
initials) with the app's tabs at the bottom on a phone, over a soft mist of aqua and sky. That
frame is not in the repository: it belongs to DVT-83.

## Team photos

`public/team/*.jpg`, portraits cropped to 4:5 (800x1000 px), referenced from `team` in
`src/features/landing/content.tsx`. Strip location metadata before adding a photo.

## Routes

| Path      | Page                                                        |
|-----------|-------------------------------------------------------------|
| `/`       | Landing page                                                |
| `/registar` | Sign-up ("Começar agora"): profile choice (diabetes, caregiver, health professional), care-circle explanation and external providers. |
| `/entrar` | Sign-in with Google, Microsoft, Apple or Facebook only. No provider is live yet: each says it is unavailable. DVT-83 wires Google OIDC. |
| `/familias` | For families and caregivers: how to start with an invite code, what they see, what to do when an alert arrives. |
| `/medicos` | For health professionals: portal, how patients connect, licence (cédula) verification. CTA opens `/registar?perfil=profissional`. |
| `/empresas` | Business plan: how it works, what the company sees and never sees, contact by email. |
| `/termos`, `/privacidade`, `/seguranca`, `/cookies` | Provisional legal pages (`src/features/legal/docs.tsx`). Review before launch. |
| anything else | 404                                                     |

## Docker

`Dockerfile` builds the static site and serves it with unprivileged nginx on port 3000
(`nginx.conf`: SPA fallback, long cache for hashed assets, no cache for `index.html`).
TLS and security headers stay in voltik-porteiro.

The app calls the API on the relative path `/v1`, so the `VITE_*` variables in the
compose files are not needed: Vite reads them only at build time, never at runtime.
