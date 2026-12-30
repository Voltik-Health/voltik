# Voltik web

The website of Voltik has three parts:

| Address | What it is |
|---|---|
| `/` | The public site: landing page, pages for families, doctors and companies, sign-up and sign-in. |
| `/apresentacao/` | A presentation page written in plain HTML, CSS and JavaScript, without React or any framework, with a captioned video. |
| `/portal` | The portal: the glucose, diary, history and alerts of a person with diabetes, for them, for their family and for their health professionals. |

React 19, TypeScript, Vite, React Router, TanStack Query and Recharts, with our own CSS.
Voltik is a project in development, not a medical device.

![The portal, on the home of a person with diabetes](public/apresentacao/portal.jpg)

- [Run it on a Mac](#run-it-on-a-mac): [install](#1-install-once), [download](#2-download-once), [start](#3-start), [what to try](#4-what-to-try), [common problems](#common-problems)
- [With the real API](#with-the-real-api) and [with our test server](#with-our-test-server) (both optional)
- [Where it is published](#where-it-is-published)
- [Architecture](#architecture) and [decisions](#decisions)
- [For the front-end course](#for-the-front-end-course): where each requirement is
- [Working on it](#working-on-it): checks, sign-in addresses, texts, colours, routes

## Run it on a Mac

Only Node.js is needed. The demo runs without our server, a database or an account: the API and
the glucose simulator work inside the browser, with people and values that are made up.

### 1. Install (once)

1. **Node.js**: download the **LTS** version for macOS from [nodejs.org](https://nodejs.org) and open the installer.
2. **Git**: open the Terminal and write `git --version`. If macOS asks to install the *command line developer tools*, accept.

Open a new Terminal window and check:

```bash
node --version    # v24.15 or later (v22.22.2 or later also works)
git --version
```

### 2. Download (once)

```bash
git clone https://github.com/Voltik-Health/voltik.git
cd voltik/apps/web
npm ci
```

### 3. Start

```bash
npm run demo
```

The browser opens <http://localhost:5173>. To stop, press `Ctrl + C` in the Terminal. To start
again another day, open the Terminal, `cd voltik/apps/web` and `npm run demo`.

### 4. What to try

| Page | Address |
|---|---|
| Landing page | <http://localhost:5173/> |
| Presentation page, without React | <http://localhost:5173/apresentacao/> |
| Portal (asks to sign in) | <http://localhost:5173/portal> |

**Sign in.** On **Entrar**, pick a person of the demo. The button **Demonstração**, in the corner
of every page, changes to another one at any time.

| Person | Who they are | What there is to see |
|---|---|---|
| Manuel Sousa | Has type 1 diabetes | Value of now with a 30-minute forecast, meals from the Portuguese food table, insulin, activity, finger-pricks, history, reports in PDF, video consultations and messages with his doctor, invitations, devices |
| Inês Sousa | Cares for three people | Each person gave her a different access: all, alerts and values, or only alerts |
| Ana Ribeiro | Doctor of six patients | List with search and order, each patient's typical day, clinical notes, reports, the consultations of the day and of the week, messages |
| Rita Moreira | New account | The first steps, from an empty account |

**The glucose simulator.** In the same panel, *Simulador de glicemia* makes the sensor go down, low,
high or silent, or gives the value that you choose. The page changes at once: the ring, the advice
and the alert. Then sign in as Inês or as Ana to see how it reaches them. Without touching it, a
new value arrives every 5 minutes, and there are always 90 days of history.

**When the network fails.** *Ligação ao servidor*, in the panel, makes the API slow, unreachable or
broken, to see how every page waits, fails and tries again.

**Only with the keyboard.** `Tab` goes through every page, `Enter` presses and `Escape` closes.
Chrome needs nothing more. In Safari, first turn on *Settings → Advanced → Press Tab to highlight each item
on a webpage* (*Definições → Avançadas → Premir a tecla Tab para realçar cada elemento numa página web*).

**A new account with a simulated sensor.** Sign in as Rita Moreira, or choose **Criar conta** and use
your own Google or Microsoft account (this needs internet). Pick *Tenho diabetes*, fill in the
profile, and in **Perfil → Dispositivos** press **Ligar um sensor simulado**: it fills the last 30
days and goes on from there. In the demo, what you write stays in this browser and is not sent
to us.

**From one person to the other.** As Manuel, book a consultation in **Médico**, or send a message to
his doctor. Then sign in as Ana: it is in **Consultas** and in **Mensagens**.

**Codes.** As Inês, `K7MQ2XRP` adds one more person (**Acompanhar alguém**). As Manuel, `MVALE-7Q4K`
gives a company plan (**Perfil → Subscrição**). *Repor tudo como no início* puts everything back.

### Common problems

| What happens | What to do |
|---|---|
| `command not found: npm` | Node.js is not installed, or this Terminal window was open before: open a new one. |
| `npm ci` warns `EBADENGINE`, or the demo stops with an error | Node.js is too old. `node --version` says which one it is; install the LTS version. |
| `Port 5173 is in use, trying another one` | Use the address that it prints. To sign in with Google or Microsoft it has to be 5173: `lsof -i :5173` says which program has it. |
| Google says `redirect_uri_mismatch`, or Microsoft `AADSTS50011` | The address of the page is not registered for Voltik. Open `http://localhost:5173`, not `127.0.0.1`. If it goes on, sign in as a person of the demo: our [registration](#sign-in-with-google-and-microsoft) is missing. |
| The portal asks to sign in again after changing between the demo and the real API | They have different accounts. Sign in again. |

## With the real API

Optional. Runs our whole backend on the Mac, in Docker: PostgreSQL, the API in Go, the forecast
service in Python and the sensor simulator.

1. Install [Docker Desktop](https://www.docker.com/products/docker-desktop/), open it and wait until it is running.
2. In `voltik/apps/web`:

   ```bash
   npm run api    # the first time takes some minutes; it says when it is ready
   npm run dev    # http://localhost:5173
   ```

3. **Criar conta** with Google or Microsoft, *Tenho diabetes*, and **Perfil → Dispositivos → Ligar um
   sensor simulado**. The values arrive within a minute.

`npm run api:stop` stops it, and the data stays. The first `npm run api` writes a `.env` at the
root of the repository, with random passwords for that computer.

There are no demo people here, only real accounts. Iris does not answer without a Gemini key
(`GEMINI_API_KEY` in `.env`), and nothing is sent by SMS. *Médico*, *Consultas* and *Mensagens* say that
they could not be updated until the server part of DVT-89 is merged. The account of a health professional
is made by hand, as in production ([database/README.md](../../database/README.md#a-health-professionals-account)).

| What happens | What to do |
|---|---|
| `Docker is not running` | Open Docker Desktop, wait until it is running, and try again. |
| `port is already allocated` | Another program uses the port 8080 or 15432. Change `PORT` or `VOLTIK_DB_PORT` in `.env` and try again. |
| `password authentication failed` | The database is from an earlier copy of the project. From the root, `docker compose --profile app down --volumes` deletes it (it only has test data). Then try again. |

## With our test server

Optional, and only while the server is on: `npm run staging` opens the web of this computer on top of
the API of staging. Only made-up data goes there.

## Where it is published

| | Address | Gets |
|---|---|---|
| Staging | <https://voltik-cgm-staging.duckdns.org> | What is merged into `staging` |
| Production | <https://voltik-cgm.duckdns.org> | What is merged into `main` |

Both run on our own server, which is not always on, so everything above works without it. Jenkins
runs the checks of each pull request, builds the image ([Dockerfile](Dockerfile)) and deploys it.
nginx serves the files ([nginx.conf](nginx.conf)) with a strict security policy
([security-headers.conf](security-headers.conf)). The web and the API share the domain, so the app
always calls the relative path `/v1`. The proxy in front of both is in `voltik-infra`
(`proxy/default.conf`).

## Architecture

```mermaid
flowchart LR
  pages["Pages<br/>features/*"] -- "useGet · useSend" --> query["TanStack Query<br/>portal/data.ts"]
  query -- "api()" --> client["api/client.ts<br/>errors in one form"]
  client -- "request, with the token" --> session["SessionProvider"]
  session -- "/v1/…" --> server[("Voltik API")]
  session -. "demo mode" .-> demo["Service worker<br/>src/demo"]
```

| Folder | What is there |
|---|---|
| `src/api/` | The only place that talks to the API (`client.ts`), and its types, generated from the contract ([api/openapi.yaml](../../api/openapi.yaml)). |
| `src/components/ui/` | The reusable pieces: `Button`, `TextField` and the other fields, `useForm`, `Dialog`, `Segmented`, `Banner`, `Loaded`, `EmptyState`, … |
| `src/features/` | One folder for each subject, with its pages, texts, styles and tests: `session`, `auth`, `portal` (frame, routes, data), `home`, `diary`, `glucose` (ring and charts), `history`, `alerts`, `careteam`, `care` (caregiver), `clinic` (health professional), `telemedicine` (video consultations and messages), `iris`, `profile`, `devices`, `start`. |
| `src/lib/` | Functions without React: dates in Lisbon time, numbers, and the clinical rules, the same as in the Android app. |
| `src/pages/`, `src/features/landing/`, `src/features/legal/` | The public site. |
| `src/demo/` | The demo: an API and a glucose simulator inside the browser ([how it works](src/demo/README.md)). It is not in the normal build. |
| `src/styles/` | `tokens.css` (generated) and `global.css`. |
| `public/apresentacao/` | The presentation page. |

**Reading.** `useGet` asks and keeps the answer; `<Loaded>` shows the four states: on its way, failed
(with a button to try again), empty, and there.

```tsx
const contacts = useGet<EmergencyContactList>('/v1/me/emergency-contacts');

<Loaded query={contacts} isEmpty={({ items }) => items.length === 0} empty={<EmptyState … />}>
  {({ items }) => <ul>{items.map((contact) => <li key={contact.id}>…</li>)}</ul>}
</Loaded>
```

**Writing.** `useSend` says which paths the change touches, and asks for them again when it works.
`useForm` checks the fields before sending, puts the errors of the server beside their fields, and
moves the focus to the first one that is wrong ([LimitsPage.tsx](src/features/profile/LimitsPage.tsx)
is a short example).

**Session.** After signing in, the token stays in `localStorage` and goes in each request as
`Authorization: Bearer`. When the page opens, `GET /v1/me` says whose it is; a 401 ends the session.
`RequireSession` keeps the portal closed to who is not signed in, and remembers the page they wanted.

**Three kinds of people.** `areas.tsx` has the parts of the portal and their menus: `/portal/paciente`,
`/portal/cuidador` and `/portal/clinico`. Someone with more than one profile changes between them.
What each one may see is decided by the API, never only by the page.

**Charts.** Every chart has a sentence that says the same and a table with the values, for who does not
see the lines. Colour never says anything alone.

## Decisions

The reasons, at more length, are in [ADR 0014](../../docs/adr/0014-web-portal.md).

| Decision | Why |
|---|---|
| Our own API, with types generated from its contract | A field that changes in the API stops the web from compiling, instead of failing in front of someone. |
| TanStack Query for what comes from the API | Keeps, repeats, cancels and refreshes the requests in one place. Otherwise every page repeats the same `useEffect`. |
| `Context` for the session, `useState` for the rest | Only the session is needed everywhere. |
| Google and Microsoft on their own pages, and back with an ID token | We never see a password, and no script from other companies runs on ours. |
| A demo inside the browser, not a fake server | The same pages and the same requests, with only Node.js to install. |
| Our own CSS, from the [design tokens](../../docs/design/tokens.json) | The same look as the Android app, light and dark, without a CSS framework. |
| PDF made by the browser, with styles for paper | The report on paper is the one on the screen. |
| The charts library only on the pages that have charts | It is the biggest file. On the home, the value of now does not wait for it. |
| Text in Portuguese and English beside each page | A missing translation does not compile. |

## For the front-end course

| Requirement | Where |
|---|---|
| **R1** Presentation page: semantic HTML, own CSS, responsive from the phone up, Flexbox and Grid | [public/apresentacao/index.html](public/apresentacao/index.html), [page.css](public/apresentacao/page.css) |
| **R2** Video with captions, and a transcript | `<video>` with two `<track>` (Portuguese and English) and the transcript below it, in the same page |
| **R3** JavaScript without a framework | [features.js](public/apresentacao/features.js) (filter), [value.js](public/apresentacao/value.js) (form with validation), [theme.js](public/apresentacao/theme.js), [video.js](public/apresentacao/video.js) |
| **R4** React: reusable components, state, a list, a detail page, a form | [components/ui](src/components/ui); [PatientsPage](src/features/clinic/PatientsPage.tsx) → [PatientPage](src/features/clinic/PatientPage.tsx); [MealPage](src/features/diary/MealPage.tsx) |
| **R5** API: reading, writing, the states, token | [client.ts](src/api/client.ts), [data.ts](src/features/portal/data.ts), [states.tsx](src/components/ui/states.tsx), [SessionProvider.tsx](src/features/session/SessionProvider.tsx). There are more than twenty kinds of write: meals, insulin, activity, finger-pricks, limits, contacts, invitations, reports, notes… |
| **R6** Keyboard, and Lighthouse accessibility of 90 or more | 100 in the 16 pages measured, of the site and of the three parts of the portal: [Lighthouse report](../../docs/deliverables/VOLTIK_Lighthouse_Web.pdf), of 30 December 2026 |
| **R7** Published, with a Git history | [Where it is published](#where-it-is-published) |
| **R8** Installation, architecture and decisions | This file |

To measure it again: open a page in Chrome, *View → Developer → Developer Tools → Lighthouse →
Accessibility*. The tests also run [axe](https://github.com/dequelabs/axe-core) on every page
([pages.test.tsx](src/features/portal/pages.test.tsx)).

## Working on it

```bash
npx tsc --noEmit      # types
npm run lint          # ESLint, with the accessibility rules for JSX
npm test -- --run     # tests (Vitest, Testing Library, axe)
npm run build         # the site, in dist/
```

Jenkins runs the first three on every pull request (`deploy_config.json` in `voltik-infra`).
`npm run dev` uses the API at `http://127.0.0.1:8080`; `VOLTIK_API_PROXY=<address> npm run dev` sends
it anywhere else.

### Sign-in with Google and Microsoft

Both open the provider's own page and come back to `/entrar`. This address has to be registered at
each of them, exactly as it is, once for each place where the web runs:

| | Where | Addresses |
|---|---|---|
| Google | Google Cloud Console → Credentials → the web client → *Authorised redirect URIs* | `http://localhost:5173/entrar`, `https://voltik-cgm-staging.duckdns.org/entrar`, `https://voltik-cgm.duckdns.org/entrar` |
| Microsoft | Microsoft Entra → App registrations → Authentication → *Single-page application* | The same three |

The ids of the two apps are public ([config.ts](src/features/auth/config.ts)). The API checks the ID
token with `GOOGLE_CLIENT_IDS` and `MICROSOFT_CLIENT_ID`; one that is empty answers "not available".
Apple and Facebook come later: the page says so.

### A real sensor, for tests

In **Perfil → Dispositivos**, *Ligar um sensor verdadeiro* gives an address and a secret for an app that
reads the sensor on an Android phone (Juggluco or xDrip+), which then sends each value to our API
([how](../../backend/README.md#testing-with-a-real-cgm-sensor)). It needs an API that the phone can
reach, so not the demo nor the one on the Mac. Real data never goes into staging.

### Texts

Portuguese (Portugal) is the default, and English the other language. Each page keeps its texts next
to it as `const pt = {...}` and `const en: typeof pt = {...}`, read with `useCopy({ pt, en })`
(`src/features/i18n`). The type makes a missing English text a compile error, and the tests open every
page in English and fail if any Portuguese is left. The language is saved in the browser
(`voltik-locale`) and applied before the first paint (`index.html`).

### Colours, spaces and type

`src/styles/tokens.css` is generated from [tokens.json](../../docs/design/tokens.json) by
`npm run tokens` (`dev`, `demo` and `build` run it first). Never edit it by hand. It is committed
because the Docker build only sees `apps/web`; a test fails if the copy is old.

Each page or piece imports its own stylesheet, but the names of the classes are shared by the whole
site. Start a new one with the name of its piece (`.report__facts`).

### Presentation page

`public/apresentacao/` is served as it is written, without a build, so opening the source in the
browser shows our own code. It has its own copy of `tokens.css` (from `npm run tokens`) and of the
fonts. `scripts/presentation.test.mjs` checks its links, headings, captions and scripts. Its inline
script is allowed by a hash in `security-headers.conf`, and `scripts/csp.test.mjs` fails when they
do not match.

### Types of the API

`npm run api-types` writes `src/api/schema.d.ts` from the contract. A test fails if it is old.

### Routes

| Path | Page |
|---|---|
| `/`, `/familias`, `/medicos`, `/empresas` | The public site |
| `/registar`, `/entrar` | Sign-up, with the choice of profile, and sign-in |
| `/termos`, `/privacidade`, `/seguranca`, `/cookies` | Provisional legal pages (`src/features/legal/docs.tsx`). Review before launch |
| `/portal/comecar`, `/portal/convite` | First steps of a new account, and joining with a code |
| `/portal/paciente` | `diario`, `historico`, `alertas`, `medico`, `iris`, `perfil` and what is inside them |
| `/portal/cuidador` | `pessoas/:patientId`, `alertas`, `convite`, `perfil` |
| `/portal/clinico` | `pacientes/:patientId`, `consultas`, `mensagens`, `convite`, `perfil` |

Every page is downloaded only when someone goes there (`src/features/portal/routes.tsx`). *Médico*,
*Consultas* and *Mensagens* are the pages of DVT-89 (`src/features/telemedicine`).

### Team photos

`public/team/*.jpg`, portraits cropped to 4:5 (800x1000 px), referenced from `team` in
`src/features/landing/content.tsx`. Strip location metadata before adding a photo.
