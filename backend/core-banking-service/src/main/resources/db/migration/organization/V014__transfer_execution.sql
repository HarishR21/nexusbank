-- Cash and work owners bind a duty to the assignment that incurred it.
ALTER TABLE organization.branch_obligations
    ADD COLUMN assignment_id uuid REFERENCES organization.employee_assignments;
CREATE INDEX open_assignment_duties ON organization.branch_obligations(assignment_id) WHERE resolved_at IS NULL;

CREATE FUNCTION organization.check_duty_assignment() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.assignment_id IS NOT NULL AND NEW.resolved_at IS NULL THEN
        PERFORM id FROM organization.employee_assignments WHERE id=NEW.assignment_id
            AND branch_id=NEW.branch_id AND ended_at IS NULL FOR UPDATE;
        IF NOT FOUND THEN
            RAISE EXCEPTION 'Duty requires a current assignment at this branch';
        END IF;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER validate_duty BEFORE INSERT OR UPDATE ON organization.branch_obligations
FOR EACH ROW EXECUTE FUNCTION organization.check_duty_assignment();

CREATE TABLE integration.employee_transfer_outbox (
    event_id uuid PRIMARY KEY,
    transfer_id uuid NOT NULL UNIQUE REFERENCES organization.employee_transfers,
    event_key uuid NOT NULL REFERENCES organization.employees,
    topic text NOT NULL DEFAULT 'nexusbank.organization.v1',
    envelope jsonb NOT NULL,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    attempts integer NOT NULL DEFAULT 0, published_at timestamptz
);
GRANT SELECT, INSERT ON integration.employee_transfer_outbox TO core_user;
