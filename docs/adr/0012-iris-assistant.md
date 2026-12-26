# 0012 — Iris: what the AI model gets and what it may say

- **Status:** accepted
- **Date:** 2026-12-24

## Context
Iris (DVT-84) answers patients' questions with Google Gemini, outside Voltik. The patient must consent first (RGPD), the model must not learn who the patient is (RNF06), and Iris must never suggest doses, diagnoses or changes of medication (RNF07).

## Decision
**Consent.** Every Iris endpoint answers 403 `consent_required` without an active `external_ai_processing` consent. The check runs on every request, so revoking it works at once.

**Data.** `internal/iris/context.go` lists the fields that may leave the server: numbers, fixed codes and relative times ("há 2 h"), plus the date of the next consultation. No names, emails, ids, birth date, brands, food names or notes. The question is written by the patient, so `redact.go` takes out emails, ids, numbers of 9 digits or more, the birth date, and the names of the patient, their emergency contacts, caregivers and clinicians. `TestNothingIdentifiesThePatient` reads the raw HTTP request. `clinical_context_snapshot` keeps what was sent after the fixed prompt.

**Clinical rules.** The prompt states them and `safety.go` checks each answer again. An answer that breaks one is replaced by a fixed text and marked `safety_guardrail_triggered`. When the latest value is low, the server puts a fixed warning first, even if the model does not answer.

**Model.** The official SDK `google.golang.org/genai` with `gemini-3.8-flash`, changed with `GEMINI_MODEL`. The client keeps the interface that meal photos and reports already used. Each question is sent alone, without the earlier ones.

**Limits.** 20 questions and 20 report summaries per user per hour. The tip of the day is claimed in the database before the model is asked, so it is asked for once a day; a failure can be tried again after an hour.

## Consequences
- A name that Voltik does not know cannot be told from any other word. The consent screen asks people not to write other people's names.
- A sequence of 9 or more digits is removed even when it is a list of glucose values.
- The rules are word patterns in Portuguese and English. They refuse some good answers, and an unusual wording can still get through. Read the answers rated `incorrect` and those marked by the guardrail.
- Follow-up questions ("e ontem?") have no context.
- The hourly limits are in memory: each API instance counts on its own and a restart resets them.
- The tip stays in the language of the day's first request. Report summaries are always in Portuguese.
- The SDK brings indirect dependencies (Google Cloud, gRPC, OpenTelemetry).

**Before real patients in production:**
- Have the text of the `external_ai_processing` consent (1.0, provisional) reviewed.
- Use a key on a paid tier, under Google's data processing terms.
- Decide on processing in the EU. The Gemini API used here does not let us choose the region. Vertex AI in an EU region does, and the same SDK supports it: `internal/gemini` changes its backend and credentials, the rest stays. Confirm first that the model is offered in that region.
