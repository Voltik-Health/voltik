-- =============================================================================
-- 000009 · Dexcom account (DVT-85). Run as voltik_migrations.
-- =============================================================================
-- Accounts of other services that the patient connects so their readings reach
-- Voltik. Each connection feeds one device, which the patient sees in the list.
BEGIN;

CREATE TABLE external_data_connections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    patient_id UUID NOT NULL REFERENCES patients(id) ON DELETE CASCADE,
    device_id UUID NOT NULL REFERENCES devices(id) ON DELETE CASCADE,
    provider VARCHAR(20) NOT NULL CHECK (provider IN ('dexcom')),
    -- Encrypted by the API (AES-256-GCM) with ENCRYPTION_KEY, which is never in
    -- the database. All three are NULL once the connection ends, or when the
    -- provider no longer accepts them and the patient has to sign in again.
    access_token BYTEA,
    refresh_token BYTEA,
    expires_at TIMESTAMPTZ,                       -- of the access token
    last_reading_at TIMESTAMPTZ,                  -- newest reading received: the next sync starts near it
    last_synced_at TIMESTAMPTZ,                   -- last time the provider answered
    next_sync_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    deleted_at TIMESTAMPTZ,                       -- ended by the patient; the readings stay
    CONSTRAINT ck_external_data_connections_tokens CHECK (
        (access_token IS NULL) = (refresh_token IS NULL) AND (access_token IS NULL) = (expires_at IS NULL)),
    CONSTRAINT ck_external_data_connections_ended CHECK (deleted_at IS NULL OR refresh_token IS NULL)
);

CREATE UNIQUE INDEX uq_external_data_connections_patient
    ON external_data_connections (patient_id, provider) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_external_data_connections_device
    ON external_data_connections (device_id) WHERE deleted_at IS NULL;
CREATE INDEX idx_external_data_connections_patient_id ON external_data_connections (patient_id);
CREATE INDEX idx_external_data_connections_device_id ON external_data_connections (device_id);
-- The job asks for the connections due, every minute.
CREATE INDEX idx_external_data_connections_due
    ON external_data_connections (next_sync_at) WHERE deleted_at IS NULL AND refresh_token IS NOT NULL;

CREATE TRIGGER trg_external_data_connections_updated_at BEFORE UPDATE ON external_data_connections
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

COMMIT;
