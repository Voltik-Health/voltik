-- Reverts 000009. The tokens are lost: patients have to connect again.
BEGIN;

DROP TABLE IF EXISTS external_data_connections;

COMMIT;
