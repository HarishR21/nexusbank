-- Written by the owning payment workflow, never from the challenge request.
CREATE TABLE payments.pending_instructions (
    id uuid PRIMARY KEY,
    customer_id uuid NOT NULL,
    action text NOT NULL CHECK (action IN ('TRANSFER','REGISTER_BENEFICIARY')),
    source_account uuid,
    amount numeric(19,2),
    destination text NOT NULL CHECK (length(trim(destination)) BETWEEN 4 AND 128),
    pending boolean NOT NULL DEFAULT true,
    revision bigint NOT NULL DEFAULT 0,
    CHECK ((action='TRANSFER' AND source_account IS NOT NULL AND amount IS NOT NULL AND amount > 0)
        OR (action='REGISTER_BENEFICIARY' AND amount IS NULL AND source_account IS NULL))
);

-- Edits, including reverting a changed amount, permanently invalidate earlier proofs.
CREATE FUNCTION payments.advance_revision() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    NEW.revision := OLD.revision + 1;
    RETURN NEW;
END;
$$;
CREATE TRIGGER instruction_revision BEFORE UPDATE ON payments.pending_instructions
FOR EACH ROW EXECUTE FUNCTION payments.advance_revision();

CREATE TABLE payments.transaction_challenges (
    id uuid PRIMARY KEY,
    operation_id uuid NOT NULL REFERENCES payments.pending_instructions(id),
    revision bigint NOT NULL,
    customer_id uuid NOT NULL,
    action text NOT NULL,
    source_account uuid,
    amount numeric(19,2),
    destination text NOT NULL,
    issued_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    attempts integer NOT NULL DEFAULT 0 CHECK (attempts BETWEEN 0 AND 5),
    verified_at timestamptz,
    consumed_at timestamptz,
    superseded_at timestamptz,
    CHECK (consumed_at IS NULL OR verified_at IS NOT NULL)
);
CREATE UNIQUE INDEX one_current_challenge ON payments.transaction_challenges(operation_id)
    WHERE superseded_at IS NULL;
CREATE INDEX customer_sends ON payments.transaction_challenges(customer_id,issued_at);
GRANT SELECT, INSERT, UPDATE ON payments.pending_instructions TO core_user;
GRANT SELECT, INSERT, UPDATE ON payments.transaction_challenges TO core_user;
