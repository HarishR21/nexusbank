-- Run as core_migrator against a freshly migrated disposable Core database.
-- No real realm or staff records are needed.
\set ON_ERROR_STOP on
BEGIN;
DO $$
DECLARE
    issuer constant text := 'http://127.0.0.1:8090/realms/employees';
    emails constant text[] := ARRAY['first@example.invalid','second@example.invalid'];
    subjects constant uuid[] := ARRAY[gen_random_uuid(), gen_random_uuid()];
    original uuid[];
BEGIN
    IF EXISTS (SELECT FROM organization.employees) THEN
        RAISE EXCEPTION 'Expected an empty disposable database';
    END IF;
    IF has_function_privilege('core_user','organization.bootstrap_managers(text,text[],uuid[])','EXECUTE') THEN
        RAISE EXCEPTION 'Runtime role must not provision managers';
    END IF;
    PERFORM organization.bootstrap_managers(issuer, emails, subjects);
    SELECT array_agg(id ORDER BY bootstrap_slot) INTO original FROM organization.employees;
    UPDATE organization.employee_identities SET activation_status='SUSPENDED' WHERE employee_id=original[1];
    PERFORM organization.bootstrap_managers(issuer, emails, subjects);
    IF (SELECT count(*) FROM organization.employees) <> 2
        OR (SELECT count(*) FROM organization.employee_identities) <> 2
        OR (SELECT count(*) FROM organization.employee_invitations) <> 2
        OR (SELECT array_agg(id ORDER BY bootstrap_slot) FROM organization.employees
            WHERE role_code='OM' AND branch_id IS NULL) IS DISTINCT FROM original
        OR NOT EXISTS (SELECT FROM organization.employee_identities
            WHERE employee_id=original[1] AND activation_status='SUSPENDED') THEN
        RAISE EXCEPTION 'Replay changed the original pair or restored access';
    END IF;
    BEGIN
        PERFORM organization.bootstrap_managers(issuer, emails, ARRAY[subjects[2],subjects[1]]);
        RAISE EXCEPTION 'Swapped subjects accepted';
    EXCEPTION WHEN raise_exception THEN
        IF SQLERRM NOT LIKE 'Bootstrap identity conflict%' THEN RAISE; END IF;
    END;
    BEGIN
        INSERT INTO organization.employees(id,email,role_code)
        VALUES (gen_random_uuid(),'third@example.invalid','OM');
        RAISE EXCEPTION 'Missing appointment approval accepted';
    EXCEPTION WHEN check_violation THEN NULL;
    END;
END;
$$;
ROLLBACK;
