CREATE TABLE organization.branch_closures (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    branch_id uuid NOT NULL REFERENCES organization.branches,
    appointment_id uuid NOT NULL REFERENCES organization.employee_assignments,
    requested_by uuid NOT NULL REFERENCES organization.employees,
    requested_at timestamptz NOT NULL DEFAULT now(),
    reason text NOT NULL,
    decision text CHECK (decision IN ('APPROVED','REJECTED')),
    decided_by uuid REFERENCES organization.employees,
    decided_at timestamptz, decision_reason text,
    CHECK (decided_by IS DISTINCT FROM requested_by),
    CHECK ((decision IS NULL) = (decided_by IS NULL))
);
CREATE UNIQUE INDEX pending_closure ON organization.branch_closures(branch_id) WHERE decision IS NULL;

-- Each source owns its reference. Resolve obligations rather than deleting history.
CREATE TABLE organization.branch_obligations (
    branch_id uuid NOT NULL REFERENCES organization.branches,
    kind text NOT NULL CHECK (kind IN ('ACCOUNT','HOME_BRANCH','CASH_SESSION','VAULT_BALANCE','PENDING_WORK')),
    reference uuid NOT NULL, resolved_at timestamptz,
    PRIMARY KEY (branch_id,kind,reference)
);
CREATE FUNCTION organization.check_obligation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    PERFORM id FROM organization.branches WHERE id=NEW.branch_id
        AND branch_type='RETAIL_BRANCH' AND status NOT IN ('CLOSING','CLOSED') FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Branch cannot accept new obligations';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER lock_obligation BEFORE INSERT OR UPDATE ON organization.branch_obligations
FOR EACH ROW WHEN (NEW.resolved_at IS NULL) EXECUTE FUNCTION organization.check_obligation();

CREATE VIEW organization.closure_blockers AS
    SELECT branch_id,kind,count(*) AS remaining FROM organization.branch_obligations
    WHERE resolved_at IS NULL GROUP BY branch_id,kind
    UNION ALL
    SELECT e.branch_id,'EMPLOYEE',count(*) FROM organization.employees e
    WHERE e.branch_id IS NOT NULL AND NOT EXISTS (
        SELECT FROM organization.employee_assignments a WHERE a.employee_id=e.id
        AND a.branch_id=e.branch_id AND a.manager AND a.ended_at IS NULL
    ) GROUP BY e.branch_id;

GRANT SELECT, INSERT, UPDATE(decision,decided_by,decided_at,decision_reason) ON organization.branch_closures TO core_user;
GRANT SELECT, INSERT, UPDATE(resolved_at) ON organization.branch_obligations TO core_user;
GRANT SELECT ON organization.closure_blockers TO core_user;
