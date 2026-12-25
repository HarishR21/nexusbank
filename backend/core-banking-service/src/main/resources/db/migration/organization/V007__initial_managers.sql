-- Only the two founding appointments precede independent approvals.
ALTER TABLE organization.employees
    ALTER COLUMN approval_id DROP NOT NULL,
    ADD COLUMN bootstrap_slot smallint UNIQUE,
    ADD CONSTRAINT appointment_source CHECK (
        (bootstrap_slot IS NULL AND approval_id IS NOT NULL) OR
        (bootstrap_slot IS NOT NULL AND bootstrap_slot IN (1, 2)
         AND approval_id IS NULL AND role_code = 'OM' AND branch_id IS NULL)
    );

-- Explicit operator command. The application role cannot appoint its own managers.
CREATE FUNCTION organization.bootstrap_managers(issuer text, emails text[], subjects uuid[])
RETURNS void LANGUAGE plpgsql AS $$
DECLARE
    staff organization.employees%ROWTYPE;
    mapping organization.employee_identities%ROWTYPE;
BEGIN
    IF issuer IS NULL OR issuer !~ '^https?://[^/]+/realms/employees$'
       OR array_length(emails, 1) IS DISTINCT FROM 2
       OR array_length(subjects, 1) IS DISTINCT FROM 2
       OR lower(emails[1]) = lower(emails[2]) OR subjects[1] = subjects[2] THEN
        RAISE EXCEPTION 'Expected two distinct employee identities';
    END IF;
    -- Serialize the pair even on an empty database. Both appointments commit together.
    PERFORM pg_advisory_xact_lock(690070);
    FOR slot IN 1..2 LOOP
        IF subjects[slot] IS NULL OR emails[slot] IS NULL OR emails[slot] !~ '^[^ @]+@[^ @]+$' THEN
            RAISE EXCEPTION 'Invalid manager identity';
        END IF;
        SELECT * INTO staff FROM organization.employees WHERE bootstrap_slot = slot FOR UPDATE;
        IF FOUND THEN
            SELECT * INTO STRICT mapping FROM organization.employee_identities
                WHERE employee_id = staff.id FOR UPDATE;
            IF staff.email <> lower(emails[slot]) OR mapping.identity_issuer <> issuer
               OR mapping.identity_subject <> subjects[slot]::text THEN
                RAISE EXCEPTION 'Bootstrap identity conflict at slot %', slot;
            END IF;
            CONTINUE;
        END IF;
        INSERT INTO organization.employees(id, email, role_code, bootstrap_slot)
            VALUES (gen_random_uuid(), lower(emails[slot]), 'OM', slot) RETURNING * INTO staff;
        INSERT INTO organization.employee_identities(id, employee_id, identity_issuer,
                identity_subject, activation_status)
            VALUES (gen_random_uuid(), staff.id, issuer, subjects[slot], 'INVITATION_PENDING')
            RETURNING * INTO mapping;
        INSERT INTO organization.employee_invitations(id, identity_id, purpose, status, provider_reference)
            VALUES (gen_random_uuid(), mapping.id, 'ACTIVATION', 'PENDING', mapping.identity_subject);
    END LOOP;
END;
$$;
REVOKE ALL ON FUNCTION organization.bootstrap_managers(text, text[], uuid[]) FROM PUBLIC;
