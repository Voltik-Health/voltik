-- Reverts 000005. Going back to global idempotency keys and barcodes fails if
-- two patients now share a key, or two foods a barcode. The household
-- servings stay hidden.
BEGIN;

DROP TRIGGER IF EXISTS trg_alerts_copy_patient ON alerts;
DROP FUNCTION IF EXISTS copy_alert_patient();
ALTER TABLE alerts DROP COLUMN IF EXISTS patient_id; -- drops idx_alerts_patient_triggered with it

ALTER TABLE clinical_reports
    DROP COLUMN time_in_target_percent,
    DROP COLUMN time_above_250_percent,
    DROP COLUMN time_below_54_percent;

DROP INDEX uq_foods_barcode_private;
DROP INDEX uq_foods_barcode_shared;
CREATE UNIQUE INDEX uq_foods_barcode_ean ON foods (barcode_ean) WHERE deleted_at IS NULL;

ALTER TABLE insulin_logs
    DROP CONSTRAINT uq_insulin_logs_patient_key,
    ADD CONSTRAINT insulin_logs_idempotency_key_key UNIQUE (idempotency_key);
ALTER TABLE meals
    DROP CONSTRAINT uq_meals_patient_key,
    ADD CONSTRAINT meals_idempotency_key_key UNIQUE (idempotency_key);
ALTER TABLE physical_activity_logs
    DROP CONSTRAINT uq_physical_activity_logs_patient_key,
    ADD CONSTRAINT physical_activity_logs_idempotency_key_key UNIQUE (idempotency_key);
ALTER TABLE heart_rate_samples
    DROP CONSTRAINT uq_heart_rate_samples_device_key,
    ADD CONSTRAINT heart_rate_samples_idempotency_key_key UNIQUE (idempotency_key);
ALTER TABLE glucose_readings
    DROP CONSTRAINT uq_glucose_readings_patient_key,
    ADD CONSTRAINT glucose_readings_idempotency_key_key UNIQUE (idempotency_key);

COMMIT;
