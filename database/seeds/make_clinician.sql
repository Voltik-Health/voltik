-- =============================================================================
-- VOLTIK · Turns an account into a health professional, on staging and local only.
-- Professionals do not register themselves (SRS UC039), and the administration
-- portal that will do this (POST /v1/admin/professionals) comes in a later phase.
--
-- It looks for the mark of a staging or local database (database/README.md) and
-- stops without it: production has none, because an account turned into a health
-- professional is never erased.
--
-- 1. The person signs in to the app once, with a test account, so that it exists.
-- 2. Change the four values below and run the whole file with a user that writes
--    (voltik_api or voltik_migrations). Do not commit the values.
-- 3. In the app: "Verificar se já está ativo", or sign in again.
--
-- When something is wrong it says what, and changes nothing.
-- =============================================================================
DO $$
DECLARE
    v_email       TEXT := 'someone@example.com';
    v_license     TEXT := 'TESTE-0001';             -- made up on staging; a different one for each professional
    v_specialty   TEXT := 'endocrinology';          -- general_practice, diabetes_nursing or clinical_nutrition
    v_institution TEXT := 'Voltik clinical team';

    v_environment  TEXT := (SELECT shobj_description(oid, 'pg_database') FROM pg_database WHERE datname = current_database());
    v_user         users%ROWTYPE;
    v_specialty_id medical_specialties.id%TYPE;
BEGIN
    IF v_environment IS NULL OR v_environment NOT IN ('staging', 'local') THEN
        RAISE EXCEPTION 'This database is not marked as staging or local, so nothing was changed. This script never runs in production.';
    END IF;

    SELECT * INTO v_user FROM users WHERE lower(email) = lower(btrim(v_email)) AND deleted_at IS NULL;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'No account has the email %. The person signs in to the app first.', v_email;
    ELSIF v_user.account_status <> 'active' THEN
        RAISE EXCEPTION 'The account % is %, not active.', v_email, v_user.account_status;
    ELSIF EXISTS (SELECT 1 FROM health_professionals WHERE user_id = v_user.id AND deleted_at IS NULL) THEN
        RAISE EXCEPTION '% is already a health professional.', v_email;
    ELSIF EXISTS (SELECT 1 FROM health_professionals WHERE license_number = btrim(v_license) AND deleted_at IS NULL) THEN
        RAISE EXCEPTION 'Another professional has the licence %.', v_license;
    END IF;

    SELECT id INTO v_specialty_id FROM medical_specialties WHERE code = v_specialty AND is_active;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'There is no active specialty with the code %.', v_specialty;
    END IF;

    INSERT INTO health_professionals (user_id, license_number, specialty_id, institution)
    VALUES (v_user.id, btrim(v_license), v_specialty_id, v_institution);
    RAISE NOTICE '% is now a health professional.', v_user.full_name;
END
$$;
