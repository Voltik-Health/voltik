-- =============================================================================
-- 000006 · Prediction service (DVT-81). Run as voltik_migrations.
-- =============================================================================
BEGIN;

-- The reading a forecast starts from. The forecast is for based_on_measured_at
-- + horizon_minutes, not for created_at + horizon_minutes: the reading can be a
-- few minutes old when the forecast is made. Older rows have none.
ALTER TABLE glucose_predictions ADD COLUMN based_on_measured_at TIMESTAMPTZ;

-- idx_glucose_predictions_patient_created (000003) starts with patient_id.
DROP INDEX IF EXISTS idx_glucose_predictions_patient_id;

-- The daily pruning deletes forecasts by age.
CREATE INDEX idx_glucose_predictions_created_at ON glucose_predictions (created_at);

COMMIT;
