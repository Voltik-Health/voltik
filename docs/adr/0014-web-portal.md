# 0014 — Web portal: how it talks to the API, signs in and runs without it

- **Status:** accepted
- **Date:** 2026-12-29

## Context
The web portal (DVT-83) shows patients, caregivers and clinicians what the Android app already does, in the same look. It is also the project of the front-end course, so it has to run on the teacher's Mac without our server, which is not always on, and each of us has to be able to explain it and to change it.

## Decision
**Stack.** React 19, TypeScript and Vite, with React Router for the pages and plain CSS made from the design tokens. No component library and no CSS framework. Every page is downloaded when someone goes there.

**Data.** One function, `api()` (`src/api/client.ts`), sends every request and turns every failure into an `ApiError` (with the `code` of the contract) or a `NetworkError`. The types are generated from `api/openapi.yaml`. TanStack Query keeps the answers by person and path:
- a page that is open asks again by itself: every minute for the glucose of one person, every 5 minutes for lists of people. A clinician's read goes into the audit log ([ADR 0011](0011-care-team-access-and-audit.md)), so lists ask less often;
- a change names the paths that it touches, and only those are asked for again;
- what is new goes with an idempotency key, the same one when the same thing is sent twice;
- when someone leaves, everything that was kept in memory goes with them.

**Session.** The API gives a token for 7 days, without a refresh. It stays in `localStorage` and goes in the `Authorization` header. The risk is a script of someone else reading it, so none can run: the Content-Security-Policy only allows our own files, React escapes what people write, and no page uses `dangerouslySetInnerHTML`.

**Sign-in.** Google and Microsoft open their own page and come back to `/entrar`.
- With Google we ask only for the ID token (`response_type=id_token`). It says who the person is and gives no access to their account. The page checks `state` and `nonce`, and takes the token out of the address at once.
- Google's own button (Google Identity Services) was the first choice. It writes styles inside the page, which our security policy does not allow, and it loads a script of Google before anyone decides to use it. Its code flow needs a secret, which a page cannot keep.
- With Microsoft we use the code flow with PKCE, which it offers to pages without a secret.

**Demo.** `npm run demo` answers `/v1` inside the browser, with Mock Service Worker, so the pages, the requests and the errors are the same ones. The readings are a function of the person and of the time: nothing is stored, and there is always a history up to this minute. The demo follows the rules of the backend (access levels, codes that work once, limits), and its answers have the types of the contract. A normal build has none of it.

**Real API on one computer.** `npm run api` starts the backend in Docker, with a simulated sensor for anyone who connects one. It is optional: signing in needs a Google or Microsoft account and our addresses registered there.

**Glucose rules.** `src/lib/glucose.ts` has the rules of the Android app (states, trends, when a value is old, what a forecast may say), with the same test cases. The two change together.

**Charts.** Recharts draws them. Each one has a sentence with the same information and a table. The library is the biggest file, so only pages with charts download it, and the value of now does not wait for it.

**Reports on paper.** The browser prints the report that is on the screen, with styles for A4. The PDF of the API stays for the Android app.

**Presentation page.** `public/apresentacao/` is HTML, CSS and JavaScript as we wrote them, outside React and without a build. It shares only the tokens, the fonts and the saved theme with the rest.

## Consequences
- Two languages, texts beside each page: a missing translation does not compile. The files are longer.
- The demo API is code to keep up to date: a change in the contract stops it from compiling, but a change in a rule of the backend does not. Trying the portal with the real API found two of these on the first day.
- A token in `localStorage` works in every tab until it ends, and signing out only forgets it. To end it on the server, the API needs a list of refused tokens or shorter sessions.
- The contract still says "Google Identity Services on the web". The token is the same, so nothing changes in the API; the text should be corrected in the next version.
- A minute is the longest that a new value takes to show. For less, the API needs to push (server-sent events).
- *Médico*, *Consultas* and *Mensagens* are the pages of DVT-89 (video consultations and messages), with the `request` of the session. The demo already answers them, with the rules of its server part. Our API does so once that part is merged; until then these three pages say that they could not be updated.
