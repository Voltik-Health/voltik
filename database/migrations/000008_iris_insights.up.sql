-- =============================================================================
-- 000008 · Iris (DVT-84). Run as voltik_migrations.
-- =============================================================================
-- The chat already has its tables since 000002 (iris_conversations,
-- iris_chat_interactions). Only the daily tip needs a place to be cached.
BEGIN;

-- One row per patient, with the tip of insight_date (a day in Portugal). The
-- next day's tip replaces it, so the table never needs pruning. The row is
-- written before the AI model is asked: insight stays NULL until it answers,
-- and two requests at the same time never ask twice.
CREATE TABLE iris_daily_insights (
    patient_id UUID PRIMARY KEY REFERENCES patients(id) ON DELETE CASCADE,
    insight_date DATE NOT NULL,
    insight TEXT CHECK (btrim(insight) <> ''),
    requested_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

COMMIT;
