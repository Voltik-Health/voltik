-- Reverts 000006. The notice texts to emergency contacts are deleted, and so
-- are the relationship labels of the caregivers.
BEGIN;

DROP INDEX IF EXISTS idx_company_invite_codes_code_upper;

DROP TABLE IF EXISTS failed_code_attempts;

ALTER TABLE caregiver_links DROP COLUMN IF EXISTS relationship;
ALTER TABLE care_invites
    DROP CONSTRAINT IF EXISTS ck_care_invite_relationship,
    DROP COLUMN IF EXISTS relationship;

DELETE FROM sms_messages WHERE purpose = 'contact_notice';
ALTER TABLE sms_messages
    DROP CONSTRAINT IF EXISTS ck_sms_purpose,
    ALTER COLUMN escalation_step SET NOT NULL,
    ALTER COLUMN alert_id SET NOT NULL,
    DROP COLUMN IF EXISTS purpose;

COMMIT;
