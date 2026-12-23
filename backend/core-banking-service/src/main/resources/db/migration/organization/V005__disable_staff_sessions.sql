CREATE FUNCTION organization.end_disabled_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE organization.portal_sessions SET ended_at=clock_timestamp(),end_reason='ACCESS_CHANGED'
    WHERE issuer=OLD.identity_issuer AND subject=OLD.identity_subject AND ended_at IS NULL;
    NEW.valid_after := clock_timestamp();
    NEW.session_id := NULL;
    RETURN NEW;
END;
$$;
CREATE TRIGGER disable_staff BEFORE UPDATE OF activation_status ON organization.employee_identities
FOR EACH ROW WHEN (NEW.activation_status IN ('REVOKED','SUSPENDED'))
EXECUTE FUNCTION organization.end_disabled_sessions();
