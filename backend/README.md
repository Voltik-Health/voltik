# Backend

The Voltik REST API, in Go. It implements the contract in [`api/openapi.yaml`](../api/openapi.yaml) and talks to PostgreSQL as the `voltik_api` role.

## Layout

Clean Architecture: each layer only calls the one below it.

| Folder | What it does |
|---|---|
| `cmd/api/` | Entry point: reads the configuration, wires the layers, serves HTTP and starts the background jobs. |
| `internal/api/` | Types and server interface **generated** from the contract. Never edit `api.gen.go` by hand. |
| `internal/handler/` | HTTP: turns requests into service calls and results or errors into the contract's responses. Middleware: request id, JSON logs, CORS, caller IP. |
| `internal/service/` | Business rules: sign-in, account, patient profile, consents, health data, diary, alerts, reports, signed file links. No HTTP, no SQL. |
| `internal/repository/` | All the SQL, with pgx. Every query hides soft-deleted rows (`deleted_at IS NULL`). |
| `internal/domain/` | Business types (`User`, `Patient`, ...), validation rules and errors. Depends on nothing. |
| `internal/auth/` | Session tokens (JWT), the authentication middleware and the identity providers (Google, Microsoft, Apple, Facebook). |
| `internal/retention/` | Daily job that erases the accounts deleted more than 30 days ago ([ADR 0006](../docs/adr/0006-account-deletion-and-data-retention.md)). |
| `internal/push/` | Firebase Cloud Messaging (HTTP v1) and the outbox of alert pushes ([ADR 0008](../docs/adr/0008-alerts-push-and-escalation.md)). |
| `internal/sms/` | Escalation texts: log only, or Twilio, and its delivery receipts. |
| `internal/simulator/` | CGM simulator of the demo sensors in staging, with the traces of `tools/cgm-traces` ([ADR 0009](../docs/adr/0009-cgm-data-sources.md)). |
| `internal/prediction/` | 30-minute glucose forecast (DVT-81): after each new sensor reading, asks the ML service (`ml/`) and saves the result; raises `predicted_low` when a drop below the range is likely. See [docs/prediction.md](../docs/prediction.md). |
| `internal/telemedicine/` | Messages between patients and clinicians, and video consultations on Jitsi ([ADR 0013](../docs/adr/0013-telemedicine.md)). The public Jitsi server is for the demo only, with fictitious data. |
| `internal/gemini/` | Gemini client (official Go SDK): meal photos, report summaries and Iris. |
| `internal/integrations/dexcom/` | Dexcom accounts (DVT-85): sign-in, tokens and the sync of the readings ([ADR 0015](../docs/adr/0015-dexcom-accounts.md)). `dexcomtest/` is a fake Dexcom for the tests. |
| `internal/encryption/` | AES-256-GCM for the secrets that the API must read again (the Dexcom tokens). |
| `internal/iris/` | The Iris assistant (DVT-84): anonymous context, clinical rules, chat and tip of the day ([ADR 0012](../docs/adr/0012-iris-assistant.md)). |
| `internal/openfoodfacts/` | Packaged products by barcode. |
| `internal/reportpdf/` | PDF of a clinical report, with the AGP chart. |
| `internal/jobs/` | Runs the background jobs every few seconds or minutes. |
| `internal/config/` | Environment variables. |
| `internal/database/` | Connection pool and transactions; `dbtest/` prepares the database of the integration tests. |

## Run it locally

To use the API without changing it, `npm run api` in [`apps/web`](../apps/web/README.md) starts all of this in Docker, with the simulator and the forecast service. To work on it:

Needs Go 1.24+ and Docker (on the Macs, run `colima start` first). From the repository root:

```bash
cp .env.example .env                                         # fill in the passwords and JWT_SECRET
docker compose up -d db                                      # PostgreSQL with the voltik and voltik_test databases
docker compose --profile tools run --rm migrate up           # apply the migrations
docker compose exec -T db psql -U voltik_migrations -d voltik < database/seeds/dev_sample_data.sql

cd backend
set -a && . ../.env && set +a                                # load .env into the shell
go run ./cmd/api                                             # http://localhost:8080/v1/health
```

Without the provider variables, every sign-in answers 503 `provider_unavailable`. The apps can keep using the mock server (`api/README.md`) until then.

## Configuration

| Variable | Required | Meaning |
|---|---|---|
| `ENVIRONMENT` | | `local` (default), `staging` or `production` |
| `PORT` | | HTTP port, default `8080` |
| `DATABASE_URL` | yes | Connection URL with the `voltik_api` role |
| `DATABASE_MAX_CONNS` | | Connections of each API instance, from 4 to 40. Default 10. PostgreSQL accepts 100 in all, and a blue/green deploy runs two instances |
| `JWT_SECRET` | yes | Signs the session tokens. At least 32 characters (`openssl rand -hex 32`), different in every environment |
| `CORS_ORIGINS` | | Comma-separated frontend origins allowed to call the API |
| `GOOGLE_CLIENT_IDS` | | Comma-separated OAuth client IDs (web and Android) |
| `MICROSOFT_CLIENT_ID` | | Application (client) ID of the Microsoft Entra app registration |
| `APPLE_CLIENT_IDS` | | Services ID and bundle ID. Apple also stays off while `identity_providers.is_active` is false |
| `FACEBOOK_APP_ID`, `FACEBOOK_APP_SECRET` | | Meta app with Facebook Login. The secret only lives on the server |
| `PUBLIC_URL` | in staging; in production, `https://` | Public address of the API, e.g. `https://voltik-cgm-staging.duckdns.org`. Goes in the signed file links and the Nightscout URL. Default `http://localhost:<PORT>`. Production refuses to start without an `https://` address |
| `FIREBASE_CREDENTIALS_FILE` or `FIREBASE_CREDENTIALS_BASE64` | in production | Service-account key of the Firebase project (file path, or the JSON in base64). Locally and in staging it is optional: pushes fail and alerts go straight to the escalation. Production refuses to start without it |
| `GEMINI_API_KEY`, `GEMINI_MODEL` | | Iris, meal photo analysis and report summaries (default model `gemini-3.8-flash`). Without the key, Iris answers 503, photos end as `failed` and reports have no summary |
| `OPENFOODFACTS_USER_AGENT` | | How the API identifies itself to Open Food Facts, with a contact email. Default `Voltik/1.0 (voltik.startup@gmail.com)` |
| `SMS_PROVIDER` | | `log` (default: texts only in the log, recorded as failed because nobody receives them) or `twilio`. In production `log` is allowed until there is a provider account, with an ERROR in the log at start-up |
| `TWILIO_ACCOUNT_SID`, `TWILIO_AUTH_TOKEN`, `TWILIO_FROM` | with `twilio` | Twilio account and sender (number or alphanumeric id). Users choose the numbers, so limit the countries in the account (*Messaging → Settings → Geo permissions*) |
| `SIMULATOR_ENABLED` | | `true` feeds the demo sensors (staging only; refused in production) |
| `ML_SERVICE_URL` | | Address of the forecast service, e.g. `http://voltik-ml-staging:5000` (must start with `http://` or `https://`). Empty: no forecasts; `GET /v1/me/predictions/latest` answers 204 and the app hides the card |
| `VIDEO_BASE_URL` | | Jitsi server of the video consultations (must start with `https://`). Default: `https://meet.ffmuc.net`, a public one that asks for no account, for the demo only; `https://kmeet.infomaniak.com` is the one in reserve |
| `DEXCOM_CLIENT_ID`, `DEXCOM_CLIENT_SECRET` | | App registered at [developer.dexcom.com](https://developer.dexcom.com). Without them, connecting an account answers 503 and nothing else changes |
| `ENCRYPTION_KEY` | with Dexcom | 32 random bytes in hexadecimal or base64 (`openssl rand -hex 32`), different in every environment. Changing it makes every patient connect again |
| `DEXCOM_REDIRECT_URI` | | The same as in the registration. Default `<PUBLIC_URL>/v1/integrations/dexcom/callback` |
| `DEXCOM_BASE_URL` | | Dexcom server. Default: the sandbox (`https://sandbox-api.dexcom.com`), and in production the European one (`https://api.dexcom.eu`), where the sandbox is refused |

The values for staging and production live in each server's `.env` (voltik-infra), never in Git.

## Background jobs

The API also runs these jobs. Each one is safe with several instances: the work is claimed with row locks (`SKIP LOCKED`), or made idempotent by unique keys.

| Job | Every | What it does |
|---|---|---|
| Push outbox | 2 s, and at once after an alert | Sends the pending alert pushes in batches of 5; retries up to 5 times, then gives up and escalates; deactivates dead tokens |
| Escalation | 30 s | Texts caregivers and emergency contacts about critical alerts nobody acknowledged, then sends the texts (not those of an alert closed meanwhile). The same outbox then sends up to 5 notices to new emergency contacts, unless the contact was removed or changed first |
| Sensor monitor | 5 min | Sensors without data for 20 minutes, about to expire or expired |
| Photo analysis | 15 s, and at once after an upload | Analyses meal photos with Gemini |
| Post-meal impact | 5 min | Glucose change in the 2 hours after each meal |
| Forecast | at once after each new sensor reading (not a fingerstick) | Up to 8 patients at a time, 4 s each; a reading that arrives during a forecast runs one more after it. A crash in one forecast stops only that one |
| Forecast pruning | 1 h | Deletes forecasts older than 7 days, 5000 at a time, except those an alert points to |
| Forecast warnings | 5 min | Resolves the `predicted_low` warnings nobody handled once their forecast time has passed, and hides them on the phones |
| Weekly reports | 10 min | On Mondays from 06:00 (Portugal), last week's report for each patient who has readings. The report is saved first (which claims it), then Iris writes its summary |
| Care invites | 1 h | Removes the invites not accepted within 72 hours, which frees their codes, and forgets the wrong codes older than a day |
| Dexcom accounts | 1 min, and at once after connecting; each account every 15 min | Brings the new readings, renews the tokens, and warns the patient when Dexcom no longer accepts them |
| Simulator | 1 min | Readings of the demo sensors (only with `SIMULATOR_ENABLED=true`) |
| Retention | daily, 03:00 UTC | Erases the accounts deleted 30 days ago |

Telling people about a change (an alert closed, a new caregiver) also happens after the answer, in `jobs.Background`: a panic there is logged and never stops the API.

On SIGTERM (a deployment), the API stops taking new work, lets each job and notification finish what it is doing, gives back the pushes and texts it claimed and did not try, and waits up to 15 seconds.

### Quotas

| What | Limit | Answer |
|---|---|---|
| Meal photos | 5 per meal; 30 per patient in 24 hours | 409 `invalid_state`; 429 `rate_limited` |
| Reports | 20 per patient in 24 hours, the ones their clinicians ask for included | 429 `rate_limited` |
| Barcode lookups in Open Food Facts | 30 per user per hour (in memory, per instance) | 429 `rate_limited` |
| Pending care invites | 10 per patient | 409 `invite_limit_reached` |
| Emergency contacts | 10 per patient, each with a different number | 409 `contact_limit_reached` or `contact_exists` |
| Notice texts to emergency contacts | 5 per patient in 24 hours, and 1 to each number | The contact is saved, without the text |
| Wrong codes (care invites, company codes) | 10 of each kind per user in an hour | 429 `rate_limited` |

A 429 carries `Retry-After` in seconds.

## Testing with a real CGM sensor

1. Install [Juggluco](https://www.juggluco.nl/) (or xDrip+) on an Android phone and connect it to the sensor (FreeStyle Libre 2/3, Dexcom G7/ONE+, …).
2. Register the sensor in Voltik (`POST /v1/me/devices`, `device_type: cgm_sensor`), then call `POST /v1/me/devices/{device_id}/nightscout-secret`.
3. In Juggluco's Nightscout settings, put the `nightscout_url` and the `api_secret` of the answer, and turn the upload on.

Each reading reaches Voltik within a minute, with alerts and push. These apps are not certified medical devices: tests only ([ADR 0009](../docs/adr/0009-cgm-data-sources.md)).

## Testing with a Dexcom account

1. At [developer.dexcom.com](https://developer.dexcom.com), create an app with the redirect URI `https://voltik-cgm-staging.duckdns.org/v1/integrations/dexcom/callback`.
2. Put `DEXCOM_CLIENT_ID`, `DEXCOM_CLIENT_SECRET` and `ENCRYPTION_KEY` in the server's `.env` and restart the API. The log says `Dexcom accounts on`.
3. In the staging app, with a patient who has no readings: *Dispositivos → Ligar novo dispositivo → Conta Dexcom*. The sandbox asks for no password: choose one of its users.

Use a patient without the simulated sensor: a moment that already has a reading is left out, so its history would hide the one of the sandbox. Real accounts need `DEXCOM_BASE_URL=https://api.dexcom.eu`, and the 5 of the limited access.

## Tests

```bash
cd backend
go test ./...          # unit tests: no database needed
go test -race ./...    # the same, checking for data races
```

The integration tests run the SQL against a real PostgreSQL 17 as `voltik_api`, so they also check the permissions. They apply the migrations themselves and empty every table before each test. Without these two variables they are skipped:

```bash
export VOLTIK_TEST_DATABASE_URL='postgres://voltik_migrations:<password>@localhost:5432/voltik_test?sslmode=disable'
export VOLTIK_TEST_API_DATABASE_URL='postgres://voltik_api:<password>@localhost:5432/voltik_test?sslmode=disable'
go test ./...
```

They refuse any database whose name does not end in `_test`. The local `db` container creates `voltik_test` on its first start (`database/local/02-test-database.sh`).
If your volume is older than that script, create it once with
`docker compose exec -T -e POSTGRES_USER=postgres db bash < database/local/02-test-database.sh`.

## Changing the contract

After a change to `api/openapi.yaml` is merged, regenerate the Go code and commit it:

```bash
cd backend
go generate ./...      # runs oapi-codegen v2.8.2 with internal/api/oapi-codegen.yaml
```

`oapi-codegen.yaml` lists the tags that are generated (`include-tags`). A ticket that implements a new group of endpoints adds its tag there.

## Rules worth knowing

- **Who is calling.** The session token only carries the user id. On every request the middleware reads the account and works out its roles from the data, so a deleted or suspended account stops working at once.
- **Patient data** is always the caller's own: `/v1/me/...` endpoints never take a patient id.
- **Followed patients.** Caregivers and clinicians read a patient's data under `/v1/patients/{patient_id}/...`. The access check and the audit row are written in one transaction (`Store.OpenPatient`). Messages and teleconsultations follow the same rule under their own paths ([ADR 0013](../docs/adr/0013-telemedicine.md)). A patient the caller cannot see answers 404, the same as one that does not exist. What a caregiver sees depends on the level: `alerts_only` gets the alerts without glucose values, `alerts_and_values` adds the values, and `full_access` adds the diary, the reports and the emergency contacts. `GET /v1/caregiving/alerts` lists the alerts of every patient a caregiver follows. Clinicians see the clinical record of the patients they follow ([ADR 0011](../docs/adr/0011-care-team-access-and-audit.md)).
- **Errors** always have the shape `{code, message, details}`. `handler/errors.go` maps each domain error to its code.
- **Logs** are one JSON line per request (method, path, status, duration, request id). Bodies, tokens, emails and user ids are never logged.
- **Audit log.** Consent changes, deletion requests, every read of a followed patient's data, the alerts a caregiver acknowledges or closes and the changes to the care team (a new level, a caregiver who leaves or is revoked, a follow-up that ends) write a row to `data_access_audit_log` in the same transaction. Repeated reads by the same person are one row in 5 minutes. The caller's IP is the `X-Real-IP` header set by Nginx, trusted only when the request comes from a private address.
- **Emails** are only kept when the provider verified them. An account can have no email.
- **Health data** is written once: batches are idempotent through `idempotency_key`, and only manual readings can be corrected. Days are calendar days in Portugal (`domain.Lisbon`).
- **Alerts never block the readings.** A failure to raise an alert, push or ask Iris is logged; the readings are already stored (RNF09).
