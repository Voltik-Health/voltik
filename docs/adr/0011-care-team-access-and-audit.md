# 0011 — Care team: who sees a patient's data

- **Status:** accepted
- **Date:** 2026-12-17

## Context
Caregivers and clinicians see the data of patients other than themselves (UC055–UC067, UC138–UC140). The SRS asks for three things:
- access ends at once when the patient revokes a caregiver or a follow-up ends;
- every read by someone else is recorded in `data_access_audit_log`, in the same transaction, with no access without a record (UC021, RNF04);
- invite and company codes cannot be guessed (UC034 A4).

## Decision
**Paths.**
- The patient's own data stays under `/v1/me/...`.
- A followed patient's data is under `/v1/patients/{patient_id}/...`.
- A user with no access answers 404, the same as for a patient that does not exist. This covers a user who never had access, a revoked link and an ended follow-up, so ids reveal nothing.

**One check, one record.** Every read of one followed patient goes through `Store.OpenPatient`. In one transaction it:
1. reads the active link or follow-up;
2. asks `domain.PatientAccess.Open(view)` whether the view is allowed and what to record;
3. writes the audit rows.

Only then does the API read the data. The lists that cover several patients check the links, read and record in one transaction as well. If the audit rows cannot be written, nothing is shown: the answer is 503 when the database is unreachable, 500 otherwise.

Repeated reads are one row: a read adds nothing when the same person read the same patient, in the same operation, less than 5 minutes before (UC021). Changes and exports have a row each.

| View | Who | Recorded as |
|---|---|---|
| Caregiver's list | any caregiver | `realtime_glucose_view`, for each patient whose values it shows |
| Caregiver's dashboard | any caregiver; values from `alerts_and_values`, diary with `full_access` | `realtime_glucose_view`, plus `food_diary_view` with `full_access` |
| Clinician's list | clinician with an active follow-up | `realtime_glucose_view`, for each patient |
| Clinical record and notes | clinician with an active follow-up | `realtime_glucose_view` and `food_diary_view`; `clinical_notes_change` when the notes change |
| Alert history | any caregiver (no values with `alerts_only`) or clinician | `realtime_glucose_view` |
| Alerts of every followed patient | any caregiver, the same way | `realtime_glucose_view`, for each patient in the page |
| Acknowledging or closing an alert | caregiver who received it | `alert_acknowledged`, `alert_closed`; `realtime_glucose_view` when it was already done |
| Reports and their PDF | `full_access` caregiver or clinician | `report_view`, `report_pdf_export` |
| New report | clinician with an active follow-up | `report_view` |
| Emergency contacts (read-only) | `full_access` caregiver | `emergency_contacts_view` |

Changes to the care team are recorded too:

| Change | Who | Recorded as |
|---|---|---|
| A caregiver's new level | the patient | `caregiver_level_changed` |
| A caregiver revoked, or who leaves | the patient, or the caregiver | `caregiver_revoked` |
| The end of a follow-up | the patient, the clinician or a platform admin | `follow_up_ended` |

**Deleted accounts.** Access ends when the deletion is requested, not when the data is erased 30 days later ([ADR 0006](0006-account-deletion-and-data-retention.md)).
- **A patient** leaves every list, and the alerts, pushes and texts still waiting are dropped.
- **A caregiver** gets no more alerts and leaves the patient's care team.
- **A clinician** ends the follow-ups before deleting the account. Patients who are deleting theirs do not count.
- One SQL rule (`accessOf`) decides who may see, change or be told about an alert.

**Codes.**
- **Care invites:**
  - codes have 8 characters and no 0, O, 1 or I;
  - they are valid for 72 hours;
  - a patient has at most 10 pending invites;
  - a wrong, used or expired code always answers 404 `invite_not_found`, and so does a clinician's code used by someone who is not a clinician.
- **Company codes:**
  - an unknown or revoked code answers 404 `code_not_found`;
  - a used or expired code, or the code of a company that is suspended or whose contract is not in force, answers 409 `code_unavailable`;
  - codes that differ only in case are the same code (unique index on `upper(code)`);
  - a patient redeems one code only.
- **Wrong codes:** 10 of a kind in an hour answer 429 until the hour has passed (`failed_code_attempts`). The attempt is saved before the code is tried and taken back when the code was right, so requests at the same time cannot pass the limit. The hourly job forgets the attempts older than a day.

**Notice to emergency contacts.**
- These changes queue a text to the contact:
  - a new contact;
  - a new number;
  - texts turned on again.
- The text goes through the SMS outbox of [ADR 0008](0008-alerts-push-and-escalation.md) (`sms_messages.purpose = contact_notice`, with no alert). The escalation texts always go first.
- It says who added the contact and how to stop. It says nothing about the patient's health.
- It is dropped if the contact was removed or changed before it went out.
- The patient chooses the numbers and their own name, so the texts cannot be used to spam or to deceive:
  - a patient sends at most 5 notices in 24 hours, and one to each number; beyond that the contact is saved without a notice;
  - the name in every text, the escalation ones included, has only letters: no links, no numbers.

## Consequences
- **No permission cache.** Revoking a caregiver or ending a follow-up cuts access at the next request. An escalation text follows the level the caregiver has when it is sent, not when it was queued.
- **The audit log says who read what, not how many times.** An app that keeps a page open adds at most one row per patient every 5 minutes, however often it asks. The Android app asks again only while it is in front (the lists and the clinician's page every 5 minutes, a caregiver's page of one person every minute) and after a push. A page about one person keeps asking about that person only: a list has everyone in it, and would write that the others were seen too.
- **The lists of patients have no pages.** The clinician's list puts the most time below range first (UC138), so the 14 days of every patient are read anyway. Each query of a list stops after 15 seconds (503), so a slow one does not keep a connection of the pool. The clinicians' lists that run at the same time take at most half of the pool (`DATABASE_MAX_CONNS`); the others wait up to 15 seconds for their turn, so many of them never leave the readings, the alerts or `/v1/health` without a connection.
- **A 404 does not say why.** The apps cannot tell "no access" from "no such patient". That is the point, but the error message must stay generic.
- **Left for other tickets:**
  - the conversation between the patient and the clinician (DVT-89, [ADR 0013](0013-telemedicine.md));
  - approving or rejecting a clinician's request (UC062);
  - demo clinicians and companies (DVT-86).
- **Added with the app (DVT-88):** the caregiver's dashboard has the current forecast (UC067), for `alerts_and_values` and `full_access`, under the same rule as the patient's own: nothing older than 15 minutes.
