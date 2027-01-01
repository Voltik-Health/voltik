# 0013 — Messages and video consultations

- **Status:** accepted
- **Date:** 2026-12-24

## Context
Patients and the clinicians who follow them exchange messages and have video consultations (DVT-89). The tables have existed since migration 000001. What was left to decide: who may write to whom, what is recorded, how a slot is booked only once, and where the video runs.

## Decision
**No migration.** The tables and their triggers are enough. Two rules hold in the database even if the API forgets them: a consultation never overlaps another of the same clinician or patient, and a report is only attached in its own patient's conversation.

**One conversation per follow-up, with the follow-up's id.** The API calls a conversation by the id of the follow-up (`assignment_id`). The row of `chat_conversations` is created with the first message, not when the invite is accepted as [ADR 0011](0011-care-team-access-and-audit.md) expected. Follow-ups that already exist need nothing.

**Access** follows ADR 0011: no active follow-up, no access, and the answer is 404. When a follow-up ends:
- the clinician loses the conversation and the consultations at once;
- the patient still reads them, and gets 409 when sending;
- the consultations not yet held are cancelled, as before.

**Audit.** Every read by a clinician is recorded in the transaction that reads, one row in 5 minutes for the same person and patient:

| Read or change | Recorded as |
|---|---|
| A conversation, or its last message in the list | `conversation_view` |
| A consultation, in the agenda or after a change | `teleconsultation_view` |
| New clinical notes | `clinical_notes_change` |
| The attached report | `report_view`, `report_pdf_export`, as before |

**Slots** are constants in the code: Monday to Friday, 09:00 to 17:00 in Portugal, 30 minutes, in the next 4 weeks. A booking that loses the race answers 409 `slot_taken`.

**Limits**, so that one person cannot fill the agenda or the phone of another:
- a patient has at most 3 consultations to come, with all their clinicians (409 `consultation_limit_reached`);
- each side sends at most 20 messages in a minute to a conversation (429 `rate_limited`), because each one is a push.

**A slot can be booked until it starts.** The SRS (UC130) asks for 2 hours of notice. Until the defence there is none, so that a consultation can be booked and held in front of the class.

**Video is a Jitsi link**, `<VIDEO_BASE_URL>/voltik-<token>`. The token is 128 random bits in 32 characters. The API gives the link only to the two sides, while the follow-up is active, from 10 minutes before the consultation to one hour after its start. The server is configuration, so it changes without a new version of the code:

| Server | Account | Use |
|---|---|---|
| `https://meet.ffmuc.net` (Freifunk München, Germany) | none | the default |
| `https://kmeet.infomaniak.com` (Infomaniak, Switzerland) | none | in reserve |
| `https://meet.jit.si` | since August 2023, [whoever opens the room signs in](https://jitsi.org/blog/authentication-on-meet-jit-si/) with Google, GitHub or Facebook | not used: the ticket asks for no account, and it was down at the end of December 2026 |

> These are public servers run by third parties, with no guarantee that they are up. Freifunk München accepts [teaching and medical care](https://ffmuc.net/wiki/knb:meet-en), but signs no data processing agreement. They are for the demo, with fictitious data only. **With real patients, Voltik must run its own Jitsi in the EU**, with signed tokens (JWT) so that only the two sides enter, and with a data protection assessment.

**Pushes carry only ids and the side of who gets them** (`chat_message`, `teleconsultation_changed`). The text and the names never go through Firebase, and a locked screen shows a generic notice. They are sent once, without the outbox of the alerts ([ADR 0008](0008-alerts-push-and-escalation.md)): the message is in the app anyway.

## Consequences
- **The patient sees the clinical notes** of a consultation, as in the clinical record. The web app says so where the clinician writes them.
- **New messages come by polling**, every 10 seconds while the conversation is open. Enough for one conversation on a screen; WebSockets if it ever is not.
- **A link that was opened keeps working** until the room empties: Jitsi does not know the consultation ended. Running our own server with tokens fixes it.
- **Not done:**
  - the push 15 minutes before a consultation: it needs a column to be sent only once;
  - hours chosen by each clinician, and public holidays;
  - the reason of the consultation, which the Android demo asks for and the table does not have;
  - the caregiver and clinician channel (`caregiver_doctor`).
- **Rescheduling needs room for one more.** The app books the new hour before it cancels the old one, so a patient with 3 consultations to come cancels one first.
- **Different from the SRS**, and it stays so for now:

| In the SRS | Here |
|---|---|
| A booking needs 2 hours of notice (UC130) | Until the slot starts |
| Rescheduling changes the hour of the same consultation (UC132) | Books another one and cancels the old one; the app says so if the old one stays |
| Notes during the consultation or up to 7 days later, with an adjusted plan (UC135) | Notes at any time, with no plan |
| A forgotten consultation becomes a no-show 1 hour after its end (UC136) | Only the clinician marks a no-show |
| Asking for a review without video (UC137) | Not done |
| Messages up to 4000 characters (UC142) | Up to 2000 |
| Charts and photos attached (UC143) | Only reports |
| Deleting a message up to 24 hours later (UC145) | Not done |
