# Demo mode

Runs the whole portal without a server, a database or an internet connection: `npm run demo`.
Everyone here is fictitious, and nothing leaves the browser.

The pages do not know about it. They call `fetch('/v1/...')` as always, and a service worker
([Mock Service Worker](https://mswjs.io)) hands each request to the functions in `handlers/`, which
answer as the real API does: same paths, same fields, same error codes (`api/openapi.yaml`). The
requests show in the Network tab of the browser. None of this goes into the normal build.

| File | What it does |
|---|---|
| `people.ts` | The people: who they are, who follows whom, and what makes the glucose of each one move. |
| `simulator.ts` | The glucose simulator: the value of a person at any instant, and the situation picked in the panel. |
| `diary.ts` | Meals, insulin and activity of any day, always the same for the same day. |
| `alerts.ts`, `stats.ts` | Alerts and metrics worked out from those readings, with the rules of the backend. |
| `visits.ts` | The video consultations: every patient of Ana has one a week, plus the ones booked in the demo. |
| `db.ts` | What the person changes, kept in the browser (`localStorage`). |
| `handlers/` | The API: one function for each endpoint. |
| `DemoPanel.tsx` | The panel to change person, situation and network. |

Readings are not stored: they are a function of the person and the time, so there are always 90 days
of them up to this minute, whatever the day the portal is opened.

`demo.test.ts` checks the rules that matter (what each permission level sees, codes that work once,
the numbers of a report against its readings, an hour that is booked only once). The types of the
answers and the paths come from the contract, so an endpoint that no longer matches it does not
compile. Messages and consultations are the exception until the server part of DVT-89 is merged:
their types are those of the pages (`features/telemedicine/api.ts`).
