# 0008 — Alerts, push notifications and escalation

- **Status:** accepted
- **Date:** 2026-11-20, amended on 2026-12-01 after the review of PR #12 and on 2026-12-21 for the forecast alerts (DVT-81)

## Context
A critical reading must reach the patient and their caregivers in under a minute (RNF08), even when Firebase is slow or down. If nobody reacts, the SRS asks for SMS to the caregivers and then to the emergency contacts (UC114–UC121). The API may run as more than one instance.

## Decision
**Alerts are written first and sent afterwards.** In the same transaction as the alert, the API creates the rows of `alert_recipients`:
- one `push` row (pending) and one `in_app` row (sent) per person: the patient, and the caregivers with an active link;
- a batch of readings raises at most one alert: for its newest reading, when that reading is the patient's latest, critical and less than 2 hours old. A phone that sends an hour of readings at once does not raise one alert per reading, and a patient already back in range gets none. A reading more than 10 minutes late is told in the past tense ("Às 14:05 a glicemia esteve em 52 mg/dL.");
- an alert of the same type from the last 30 minutes (by reading time, or by when it was raised) is not repeated: a pending one is from then on about the latest reading (value, time, and the texts still to send), and an acknowledged or resolved one stays as it is. A dismissed one (a false alarm) does not count;
- deleting a manual reading, or correcting it to a value inside the critical limits, dismisses its pending alert and stops the escalation. What is left is checked again: a corrected value may be critical, and so may the latest reading after a deletion.

**Who sees what.** Only people who still have access act on an alert: the patient, and caregivers whose link is still active. A caregiver whose link was revoked gets 404, no more pushes and no `alert_closed`. A caregiver with `alerts_only` permission learns that something happened, never the value: the push body, the SMS and the API answers leave it out. Emergency contacts get the value, because they may have to act without the app.

The pending push rows are the **outbox**:
- a worker inside the API claims them, 5 at a time, with `FOR UPDATE SKIP LOCKED` and a 2-minute lease, and sends them through the FCM HTTP v1 API. Each claim counts an attempt;
- it uses a service-account token from `golang.org/x/oauth2/jwt`, not the Firebase Admin SDK, which needs Go 1.25 in its recent versions;
- a token is deactivated (UC009) only when FCM answers `UNREGISTERED`. A plain 404 is not enough: a wrong `project_id` gives 404 for every token and would switch off every phone. `INVALID_ARGUMENT` deactivates it only when FCM says the registration token is invalid: other `INVALID_ARGUMENT` errors are about the message. A temporary failure is retried after 1, 2, 4 and 8 seconds;
- a push claimed 5 times without a result (the worker died while sending) is given up, and its alert escalated at once;
- the result is written with the attempt it was claimed with, so a worker whose lease expired changes nothing, and with its own deadline, so a push that was sent while the API was stopping is still recorded. On shutdown, the pushes claimed and not tried are given back;
- the worker is woken as soon as an alert is raised, and a panic in it is logged without stopping it.

**Forecast alerts (`predicted_low`, DVT-81).** The forecast service ([ADR 0010](0010-glucose-forecast-service.md)) raises them through the same outbox, with these differences:
- severity `warning`, so there is **no SMS escalation**: it is a forecast, not a measured value;
- sent with high priority, so it wakes the phone, and with a time-to-live that ends at the forecast time (the reading it starts from + 30 minutes): a warning is useless later, so FCM drops it instead of delivering it late, and one still queued then is not sent. The app files it in the critical channel and stops showing it after 30 minutes; a job resolves it on the server once its time has passed, so it no longer counts as pending;
- one per patient every 30 minutes (`source_prediction_id` instead of a reading), also when the last one was dismissed as a false alarm; a pending one gets the newer forecast's text and time;
- none while a `critical_low` of the last 30 minutes is pending (SRS UC115 A1);
- only when the glucose is not low yet (at or above `target_min`, above the range too). Below it, the measured-value alerts already apply.

**Escalation (UC117)** is another worker, every 30 seconds:
- a critical alert still pending 3 minutes later texts the caregivers that have a phone;
- every 3 minutes after that, it texts the next emergency contact by priority, until someone acknowledges or the contacts run out;
- a push that could not be sent brings the escalation forward (UC116 A1);
- an alert whose reading, patient or patient account was deleted stops escalating;
- every text is a row of `sms_messages`, the technical log the SRS asks for, because emergency contacts have no account and so no recipient row;
- a text whose alert was closed, or whose caregiver's link was revoked, before it went out is not sent (recorded as failed, with the reason);
- a temporary failure of the provider is retried up to 3 times; a permanent one (an invalid number) fails at once. Phone numbers are masked in provider errors before they are logged or stored;
- the texts carry the patient's name, the value and the time, never a diagnosis or a dose.

**SMS provider.**
- `SMS_PROVIDER=log` (the default) writes the texts to the log only, with the number masked, and records each one as failed: nobody received it. The escalation runs in full, without a provider account. In production the API allows it, so the escalation can be shown before there is an account, but logs an ERROR at start-up.
- `SMS_PROVIDER=twilio` sends them through Twilio. Its status callbacks (`POST /v1/webhooks/sms`, with the `X-Twilio-Signature` checked) record the delivery (UC121).

## Consequences
- **Nothing is lost on a restart or a Firebase outage:** the rows wait in the database.
- **Several instances never send the same push twice:** the row lease guarantees it.
- **Push is optional locally and in staging.** Without Firebase credentials every push fails at once and the escalation takes over; in staging that means texts in the log. **Production refuses to start** without Firebase credentials or with a `PUBLIC_URL` that is not `https://`: alerts must never fail silently there.
- **Real SMS cost money** (about €0.05 each to Portugal). Twilio is US-based: for production with real patients, choose an EU-hosted provider (SRS 2.2) and add its sender next to `sms.Twilio`.
- **Email** (`channel = email`) is in the model but not sent yet.
