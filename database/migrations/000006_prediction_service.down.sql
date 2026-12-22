-- Reverts 000006.
BEGIN;

DROP INDEX IF EXISTS idx_glucose_predictions_created_at;
CREATE INDEX IF NOT EXISTS idx_glucose_predictions_patient_id ON glucose_predictions (patient_id);
ALTER TABLE glucose_predictions DROP COLUMN IF EXISTS based_on_measured_at;

COMMIT;
