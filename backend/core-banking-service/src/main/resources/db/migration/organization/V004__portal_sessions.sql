CREATE TABLE organization.portal_sessions (
    reference uuid PRIMARY KEY,
    issuer text NOT NULL,
    subject text NOT NULL,
    provider_session text NOT NULL,
    started_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    last_activity timestamptz NOT NULL DEFAULT clock_timestamp(),
    ended_at timestamptz,
    end_reason text,
    UNIQUE (issuer, subject, provider_session)
);
CREATE INDEX portal_history ON organization.portal_sessions (issuer, subject, started_at DESC, reference);
GRANT SELECT, INSERT, UPDATE ON organization.portal_sessions TO core_user;

CREATE FUNCTION organization.invalidate_staff_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE organization.employee_identities
       SET valid_after=clock_timestamp(), session_id=NULL, updated_at=now(), version=version+1
     WHERE employee_id=OLD.id;
    UPDATE organization.portal_sessions s SET ended_at=clock_timestamp(), end_reason='ACCESS_CHANGED'
      FROM organization.employee_identities i WHERE i.employee_id=OLD.id
       AND s.issuer=i.identity_issuer AND s.subject=i.identity_subject AND s.ended_at IS NULL;
    RETURN NEW;
END;
$$;
CREATE TRIGGER invalidate_staff_access AFTER UPDATE OF employed, branch_id, role_code, email
ON organization.employees FOR EACH ROW
WHEN (OLD.employed IS DISTINCT FROM NEW.employed OR OLD.branch_id IS DISTINCT FROM NEW.branch_id
    OR OLD.role_code IS DISTINCT FROM NEW.role_code OR OLD.email IS DISTINCT FROM NEW.email)
EXECUTE FUNCTION organization.invalidate_staff_sessions();
