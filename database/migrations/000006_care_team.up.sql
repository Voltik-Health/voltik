-- =============================================================================
-- 000006 · Care team (DVT-87). Run as voltik_migrations.
-- =============================================================================
-- The care team tables (care_invites, caregiver_links,
-- patient_professional_assignments, emergency_contacts, company_invite_codes)
-- already exist since 000002. This migration only adds what the API needs on
-- top of them.
BEGIN;

-- ---------------------------------------------------------------------------
-- 1. sms_messages: texts that are not part of an alert escalation
-- ---------------------------------------------------------------------------
-- A new emergency contact gets a text that tells them who added them (UC050).
-- It goes through the same outbox as the escalation texts, without an alert.
ALTER TABLE sms_messages
    ADD COLUMN purpose VARCHAR(20) NOT NULL DEFAULT 'escalation'
        CHECK (purpose IN ('escalation', 'contact_notice')),
    -- The patient of a notice: it counts towards the patient's daily limit even
    -- after the contact is removed, and leaves with the account (GDPR). The
    -- patient of an escalation is the one of its alert.
    ADD COLUMN patient_id UUID REFERENCES patients(id) ON DELETE CASCADE,
    ALTER COLUMN alert_id DROP NOT NULL,
    ALTER COLUMN escalation_step DROP NOT NULL,
    ADD CONSTRAINT ck_sms_purpose CHECK (
           (purpose = 'escalation' AND alert_id IS NOT NULL AND escalation_step IS NOT NULL
            AND patient_id IS NULL)
        OR (purpose = 'contact_notice' AND alert_id IS NULL AND escalation_step IS NULL
            AND alert_recipient_id IS NULL AND patient_id IS NOT NULL));
CREATE INDEX idx_sms_messages_patient_id ON sms_messages (patient_id, created_at) WHERE patient_id IS NOT NULL;

-- One contact per number: a number listed twice would get two texts for the
-- same alert. Until this ticket no endpoint created contacts.
ALTER TABLE emergency_contacts
    ADD CONSTRAINT uq_emergency_contact_phone UNIQUE (patient_id, phone);

-- ---------------------------------------------------------------------------
-- 2. How a caregiver is related to the patient
-- ---------------------------------------------------------------------------
-- An optional label the patient gives ("Filha"), shown only to the patient.
-- The invite carries it and accepting the invite copies it to the link.
ALTER TABLE care_invites
    ADD COLUMN relationship VARCHAR(50) CHECK (btrim(relationship) <> ''),
    ADD CONSTRAINT ck_care_invite_relationship CHECK (relationship IS NULL OR invite_type = 'caregiver');
ALTER TABLE caregiver_links
    ADD COLUMN relationship VARCHAR(50) CHECK (btrim(relationship) <> '');

-- ---------------------------------------------------------------------------
-- 3. failed_code_attempts: wrong codes typed by a user
-- ---------------------------------------------------------------------------
-- 10 wrong codes of a kind in an hour block that kind for the rest of the
-- hour (UC034 A4), so codes cannot be guessed. The row is saved before the
-- code is tried and deleted when the code was right. The hourly job deletes
-- the rows older than a day.
CREATE TABLE failed_code_attempts (
    id BIGSERIAL PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_kind VARCHAR(20) NOT NULL CHECK (code_kind IN ('care_invite', 'company_licence')),
    attempted_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_failed_code_attempts_user ON failed_code_attempts (user_id, code_kind, attempted_at);
CREATE INDEX idx_failed_code_attempts_attempted_at ON failed_code_attempts (attempted_at);

-- ---------------------------------------------------------------------------
-- 4. Company codes are looked up without regard to case (UC034)
-- ---------------------------------------------------------------------------
-- So two codes cannot differ only in case ('ACME-1' and 'acme-1').
CREATE UNIQUE INDEX uq_company_invite_codes_code_upper ON company_invite_codes (upper(code));

-- ---------------------------------------------------------------------------
-- 5. The pending alerts of a patient, counted in the lists of followed patients
-- ---------------------------------------------------------------------------
CREATE INDEX idx_alerts_patient_pending ON alerts (patient_id) WHERE ack_status = 'pending';

-- ---------------------------------------------------------------------------
-- 6. Repeated reads are one audit row in 5 minutes (UC021)
-- ---------------------------------------------------------------------------
-- Each read looks for the last row of the same person, patient and operation.
-- The new index also finds the rows of a person, as the old one did.
CREATE INDEX idx_data_access_audit_log_reads
    ON data_access_audit_log (actor_user_id, target_patient_id, operation, created_at DESC);
DROP INDEX idx_data_access_audit_log_actor_user_id;

COMMIT;
