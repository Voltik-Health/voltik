-- Reverts 000006. The notice texts to emergency contacts are deleted, and so
-- are the relationship labels of the caregivers.
BEGIN;

CREATE INDEX IF NOT EXISTS idx_data_access_audit_log_actor_user_id ON data_access_audit_log (actor_user_id);
DROP INDEX IF EXISTS idx_data_access_audit_log_reads;
DROP INDEX IF EXISTS idx_alerts_patient_pending;
DROP INDEX IF EXISTS uq_company_invite_codes_code_upper;

DROP TABLE IF EXISTS failed_code_attempts;

ALTER TABLE caregiver_links DROP COLUMN IF EXISTS relationship;
ALTER TABLE care_invites
    DROP CONSTRAINT IF EXISTS ck_care_invite_relationship,
    DROP COLUMN IF EXISTS relationship;

ALTER TABLE emergency_contacts DROP CONSTRAINT IF EXISTS uq_emergency_contact_phone;

DELETE FROM sms_messages WHERE purpose = 'contact_notice';
DROP INDEX IF EXISTS idx_sms_messages_patient_id;
ALTER TABLE sms_messages
    DROP CONSTRAINT IF EXISTS ck_sms_purpose,
    ALTER COLUMN escalation_step SET NOT NULL,
    ALTER COLUMN alert_id SET NOT NULL,
    DROP COLUMN IF EXISTS patient_id,
    DROP COLUMN IF EXISTS purpose;

COMMIT;
