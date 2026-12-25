CREATE TABLE organization.employee_transfers (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id uuid NOT NULL REFERENCES organization.employees,
    source_assignment_id uuid NOT NULL REFERENCES organization.employee_assignments,
    source_branch_id uuid NOT NULL REFERENCES organization.branches,
    destination_branch_id uuid NOT NULL REFERENCES organization.branches,
    source_manager_assignment uuid NOT NULL REFERENCES organization.employee_assignments,
    destination_manager_assignment uuid NOT NULL REFERENCES organization.employee_assignments,
    requested_by uuid NOT NULL REFERENCES organization.employees,
    reason text NOT NULL CHECK (btrim(reason) <> ''),
    requested_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    expires_at timestamptz NOT NULL DEFAULT clock_timestamp() + interval '3 days',
    stage text NOT NULL DEFAULT 'DESTINATION' CHECK (stage IN
        ('DESTINATION','OPERATIONS','DECLINED','OVERRIDE','REJECTED','CANCELLED','EXPIRED','EXECUTED','FAILED')),
    version bigint NOT NULL DEFAULT 0,
    destination_assignment_id uuid UNIQUE REFERENCES organization.employee_assignments,
    executed_at timestamptz, failure_reason text,
    CHECK (source_branch_id <> destination_branch_id),
    CHECK ((stage='EXECUTED') = (destination_assignment_id IS NOT NULL)),
    CHECK ((stage='EXECUTED') = (executed_at IS NOT NULL)),
    CHECK ((stage='FAILED') = (failure_reason IS NOT NULL))
);
CREATE UNIQUE INDEX one_pending_transfer ON organization.employee_transfers(employee_id)
    WHERE stage IN ('DESTINATION','OPERATIONS','OVERRIDE');
CREATE INDEX transfer_source ON organization.employee_transfers(source_branch_id,requested_at);
CREATE INDEX transfer_destination ON organization.employee_transfers(destination_branch_id,requested_at);

CREATE TABLE organization.transfer_decisions (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    transfer_id uuid NOT NULL REFERENCES organization.employee_transfers,
    stage text NOT NULL, action text NOT NULL, actor_id uuid NOT NULL REFERENCES organization.employees,
    reason text, decided_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    original_decision_id uuid REFERENCES organization.transfer_decisions,
    UNIQUE(transfer_id,stage),
    CHECK ((action='OVERRIDE') = (original_decision_id IS NOT NULL)),
    CHECK (action='APPROVE' OR nullif(btrim(reason),'') IS NOT NULL)
);
GRANT SELECT, INSERT, UPDATE(stage,version,destination_assignment_id,executed_at,failure_reason)
    ON organization.employee_transfers TO core_user;
GRANT SELECT, INSERT ON organization.transfer_decisions TO core_user;
