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

**Slots** are constants in the code: Monday to Friday, 09:00 to 17:00 in Portugal, 30 minutes. A booking that loses the race answers 409 `slot_taken`.

**Video is a Jitsi link**, `https://meet.jit.si/voltik-<token>`. The token is 128 random bits in 32 characters. The API gives the link only to the two sides, from 10 minutes before the consultation to one hour after its start.

> `meet.jit.si` is a public server run by a third party. It is for the demo, with fictitious data only. **With real patients, Voltik must run its own Jitsi in the EU**, with signed tokens (JWT) so that only the two sides enter, and with a data protection assessment.

**Pushes carry ids only** (`chat_message`, `teleconsultation_changed`). The text and the names never go through Firebase, and a locked screen shows a generic notice. They are sent once, without the outbox of the alerts ([ADR 0008](0008-alerts-push-and-escalation.md)): the message is in the app anyway.

## Consequences
- **The patient sees the clinical notes** of a consultation, as in the clinical record. The web app says so where the clinician writes them.
- **New messages come by polling**, every 10 seconds while the conversation is open. Enough for one conversation on a screen; WebSockets if it ever is not.
- **A link that was opened keeps working** until the room empties: Jitsi does not know the consultation ended. Running our own server with tokens fixes it.
- **Not done:**
  - the push 15 minutes before a consultation: it needs a column to be sent only once;
  - hours chosen by each clinician, and public holidays;
  - the reason of the consultation, which the Android demo asks for and the table does not have;
  - the caregiver and clinician channel (`caregiver_doctor`).
