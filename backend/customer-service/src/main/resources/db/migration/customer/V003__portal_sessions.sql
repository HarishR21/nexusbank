CREATE TABLE customer.portal_sessions (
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
CREATE INDEX portal_history ON customer.portal_sessions (issuer, subject, started_at DESC, reference);
GRANT SELECT, INSERT, UPDATE ON customer.portal_sessions TO customer_user;

CREATE FUNCTION customer.invalidate_customer_sessions() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    UPDATE customer.portal_sessions SET ended_at=clock_timestamp(), end_reason='ACCESS_CHANGED'
    WHERE issuer=OLD.identity_issuer AND subject=OLD.identity_subject AND ended_at IS NULL;
    RETURN NEW;
END;
$$;
CREATE TRIGGER invalidate_customer_access AFTER UPDATE OF digital_banking_status
ON customer.customer_identities FOR EACH ROW
WHEN (NEW.digital_banking_status IN ('SUSPENDED','DEACTIVATED'))
EXECUTE FUNCTION customer.invalidate_customer_sessions();
