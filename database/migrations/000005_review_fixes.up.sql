-- =============================================================================
-- 000005 · Fixes from the review of PR #12 (DVT-79). Run as voltik_migrations.
-- =============================================================================
BEGIN;

-- ---------------------------------------------------------------------------
-- 1. Idempotency keys are unique per patient, not across all patients
-- ---------------------------------------------------------------------------
-- A key already used by another patient made a reading count as a duplicate
-- and be dropped, without an alert. Heart rate has no patient column: its key
-- is unique per device, and a device belongs to one patient.
ALTER TABLE glucose_readings
    DROP CONSTRAINT glucose_readings_idempotency_key_key,
    ADD CONSTRAINT uq_glucose_readings_patient_key UNIQUE (patient_id, idempotency_key);
ALTER TABLE heart_rate_samples
    DROP CONSTRAINT heart_rate_samples_idempotency_key_key,
    ADD CONSTRAINT uq_heart_rate_samples_device_key UNIQUE (device_id, idempotency_key);
ALTER TABLE physical_activity_logs
    DROP CONSTRAINT physical_activity_logs_idempotency_key_key,
    ADD CONSTRAINT uq_physical_activity_logs_patient_key UNIQUE (patient_id, idempotency_key);
ALTER TABLE meals
    DROP CONSTRAINT meals_idempotency_key_key,
    ADD CONSTRAINT uq_meals_patient_key UNIQUE (patient_id, idempotency_key);
ALTER TABLE insulin_logs
    DROP CONSTRAINT insulin_logs_idempotency_key_key,
    ADD CONSTRAINT uq_insulin_logs_patient_key UNIQUE (patient_id, idempotency_key);

-- ---------------------------------------------------------------------------
-- 2. A barcode is unique among the foods everyone sees
-- ---------------------------------------------------------------------------
-- A custom food that only its author sees no longer blocks its barcode for
-- the others (and a 409 no longer tells them it exists).
DROP INDEX uq_foods_barcode_ean;
CREATE UNIQUE INDEX uq_foods_barcode_shared ON foods (barcode_ean)
 WHERE deleted_at IS NULL AND (is_verified OR data_source <> 'user_custom');
CREATE UNIQUE INDEX uq_foods_barcode_private ON foods (created_by_user_id, barcode_ean)
 WHERE deleted_at IS NULL AND NOT is_verified AND data_source = 'user_custom';

-- ---------------------------------------------------------------------------
-- 3. Reports: the fixed bands of the international consensus
-- ---------------------------------------------------------------------------
-- time_in/below/above_range_percent now hold the consensus bands
-- (70-180 mg/dL); these columns add the level 2 bands and the time in the
-- patient's own target range. Reports from before 000005 have NULL here.
ALTER TABLE clinical_reports
    ADD COLUMN time_below_54_percent DECIMAL(5,2) CHECK (time_below_54_percent BETWEEN 0.00 AND 100.00),
    ADD COLUMN time_above_250_percent DECIMAL(5,2) CHECK (time_above_250_percent BETWEEN 0.00 AND 100.00),
    ADD COLUMN time_in_target_percent DECIMAL(5,2) CHECK (time_in_target_percent BETWEEN 0.00 AND 100.00);

-- ---------------------------------------------------------------------------
-- 4. Household servings wait for a nutrition review
-- ---------------------------------------------------------------------------
-- The first 000004 shipped estimated household servings ("1 prato (300 g)")
-- as verified. Until someone with nutrition training reviews them, only the
-- values per 100 g (or 100 ml) of the INSA table are offered.
UPDATE food_servings s SET deleted_at = now()
  FROM foods f
 WHERE f.id = s.food_id AND f.data_source = 'insa' AND s.deleted_at IS NULL
   AND s.serving_description NOT IN ('100 g', '100 ml');

-- ---------------------------------------------------------------------------
-- 5. alerts: the patient, copied from the source, for the alert history
-- ---------------------------------------------------------------------------
-- The patient still comes from the alert's source (000002). A trigger copies
-- it here, so it can never disagree with the source, and a patient's alert
-- history reads its own alerts through an index instead of joining every
-- alert of the database with its source.
ALTER TABLE alerts ADD COLUMN patient_id UUID REFERENCES patients(id) ON DELETE CASCADE;
UPDATE alerts a SET patient_id = COALESCE(
    (SELECT gr.patient_id FROM glucose_readings gr WHERE gr.id = a.source_reading_id),
    (SELECT gp.patient_id FROM glucose_predictions gp WHERE gp.id = a.source_prediction_id),
    (SELECT dv.patient_id FROM devices dv WHERE dv.id = a.device_id));
ALTER TABLE alerts ALTER COLUMN patient_id SET NOT NULL;
CREATE INDEX idx_alerts_patient_triggered ON alerts (patient_id, triggered_at DESC, id DESC);

CREATE FUNCTION copy_alert_patient() RETURNS trigger
    LANGUAGE plpgsql AS $$
BEGIN
    NEW.patient_id := COALESCE(
        (SELECT patient_id FROM glucose_readings WHERE id = NEW.source_reading_id),
        (SELECT patient_id FROM glucose_predictions WHERE id = NEW.source_prediction_id),
        (SELECT patient_id FROM devices WHERE id = NEW.device_id));
    RETURN NEW;
END
$$;
CREATE TRIGGER trg_alerts_copy_patient
    BEFORE INSERT OR UPDATE OF source_reading_id, source_prediction_id, device_id, patient_id ON alerts
    FOR EACH ROW EXECUTE FUNCTION copy_alert_patient();

COMMIT;
