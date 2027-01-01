# 0015 — Reading a patient's Dexcom account

- **Status:** accepted
- **Date:** 2027-01-01

## Context
DVT-85 lets patients with a Dexcom sensor connect their account, so their history reaches Voltik without typing anything (UC082). The official API v3 uses OAuth 2.0 and has rules that shape the design:
- outside the US each reading is available about 3 hours after it was measured (1 hour in the US);
- a code works once, for 1 minute, and a refresh token works once: each answer brings the next one;
- one server per region, and a sandbox with fictitious accounts;
- until Dexcom approves the app, at most 5 real accounts.

## Decision
**The tokens are encrypted by the API.** AES-256-GCM with `ENCRYPTION_KEY`, which only the server has. Each value is tied to its patient and its purpose, so a copy in another row does not open. They are erased when the patient removes the sensor, replaces it or deletes the account, and when Dexcom refuses them.

**The app finishes the connection, not the callback.** The ticket had the callback exchange the code. The callback has no session, so anyone could send a patient the last address of *their own* sign-in, and that patient's Voltik would show another person's glucose, or the other way round. Instead:
1. `GET /v1/me/integrations/dexcom/connect` gives the Dexcom page, with a signed `state` that names the patient and lasts 10 minutes;
2. the callback only opens the app (`voltik://dexcom`, `voltik-staging://dexcom`) with what Dexcom sent, the code encrypted together with its `state`;
3. the app sends it to `POST /v1/me/integrations/dexcom` with its session, and the API exchanges the code only when the `state` is of that same patient.

Another app that took the same address would get a code it cannot use: it opens only with that `state`, which the API accepts only from that patient. Without the encryption, someone could bring the code to their own account with a `state` of their own, and read the glucose of another person. The Dexcom documentation does not mention PKCE, which would be the usual protection.

**A connected account is a sensor.** It appears in the devices as `Dexcom`, with `connected_account: dexcom`. There is still one CGM sensor in use at a time: the patient agrees before another one is replaced. Removing it ends the connection, and its readings stay.

**A job every 15 minutes, in the API.** It asks `dataRange` and then the readings: the last 30 days the first time and once a day, otherwise from 24 hours before the newest one, because phones without internet send theirs later. The key is `dexcom:<recordId>`, so nothing is stored twice. Accounts are claimed with row locks, as in the other jobs.

**No alert and no forecast from these readings** (UC082 A1). They are hours old: "A glicemia está em 52" would be false. For the same reason the monitor of silent sensors leaves these out until a whole day goes by without an answer from Dexcom. Then the sensor is `disconnected` and the patient is warned, as when Dexcom refuses the account, but the tokens stay: if it was our fault (another key, a registration that ended), the next sync that works undoes it.
- A moment that another sensor source already gave (2 minutes around it) is left out, or the statistics would count it twice.
- The impact of a meal is computed again when its readings arrive.

**Only a clear refusal disconnects.** `invalid_grant` erases the tokens, marks the sensor `disconnected` and warns the patient, who connects again and keeps the same sensor. Dexcom being down, our registration being wrong or another key in the server change nothing: the next sync tries again.

## Consequences
- **Someone has to register the app** at developer.dexcom.com, with the redirect URI of each environment, and put `DEXCOM_CLIENT_ID`, `DEXCOM_CLIENT_SECRET` and `ENCRYPTION_KEY` in the server. Without them the endpoints answer 503 `provider_unavailable` and the rest works.
- **Changing `ENCRYPTION_KEY` loses the connections:** they stop syncing, with a warning in the log, until the patients connect again.
- **Staging uses the sandbox and production the European server** (`DEXCOM_BASE_URL` changes it; the sandbox is refused in production). Dexcom documents the sign-in pages only for the US and the sandbox: the European one has to be tried with a real account.
- **Not for live monitoring.** The app says so before connecting. Someone who needs alerts uses a sensor read by the phone ([ADR 0009](0009-cgm-data-sources.md)).
- **Dexcom has no endpoint to revoke a token.** Voltik forgets its own; to remove the permission there, the patient does it on the Dexcom site.
- **The portal shows the sensor but does not connect it:** the way back from Dexcom opens the Android app.
