-- Every retry is tied to the reviewed revision and the last observed attempt.
CREATE TABLE workflow.execution_attempts (
    request_id uuid NOT NULL REFERENCES workflow.requests,
    attempt integer NOT NULL CHECK (attempt > 0),
    actor uuid REFERENCES organization.employees,
    outcome text NOT NULL,
    failure text,
    reason text,
    recorded timestamptz NOT NULL DEFAULT clock_timestamp(),
    PRIMARY KEY (request_id,attempt),
    CHECK ((outcome='FAILED') = (failure IS NOT NULL))
);
CREATE UNIQUE INDEX one_completed_execution ON workflow.execution_attempts(request_id)
    WHERE outcome='EXECUTED';
GRANT SELECT,INSERT ON workflow.execution_attempts TO core_user;

-- Recover already decided items without replaying any domain side effects.
UPDATE workflow.requests w SET execution=CASE
    WHEN w.kind='CLOSURE' AND b.status='CLOSING' THEN 'AWAITING_CONFIRMATION'
    WHEN b.status='CLOSED' THEN 'EXECUTED' ELSE 'RECONCILIATION' END
FROM organization.branches b WHERE w.kind='CLOSURE' AND w.branch=b.id AND w.status='APPROVED';
UPDATE workflow.requests w SET execution='EXECUTED'
WHERE w.status='APPROVED' AND w.execution IS NULL AND
    ((w.kind='APPOINTMENT' AND EXISTS (SELECT FROM organization.employees e WHERE e.approval_id=w.reference))
    OR (w.kind='RECOVERY' AND EXISTS (SELECT FROM organization.employee_recoveries r
        WHERE r.id=w.reference AND r.approved_by IS NOT NULL)));
INSERT INTO workflow.execution_attempts(request_id,attempt,actor,outcome,failure,recorded)
SELECT w.id,1,e.actor,w.execution,w.failure,e.recorded FROM workflow.requests w
JOIN workflow.events e ON e.request_id=w.id AND e.node=w.node AND e.action='APPROVE'
WHERE w.status='APPROVED' AND w.execution IS NOT NULL;
