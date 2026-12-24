ALTER TABLE organization.employee_recoveries ADD COLUMN verified_at timestamptz NOT NULL DEFAULT now();

CREATE TABLE workflow.requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    reference uuid NOT NULL, revision int NOT NULL, kind text NOT NULL, maker uuid NOT NULL,
    requester uuid NOT NULL, branch uuid, subject uuid, evidence text NOT NULL,
    submitted timestamptz NOT NULL, deadline timestamptz NOT NULL,
    definition text, instance text UNIQUE, task text UNIQUE, node text, role text NOT NULL,
    scope uuid, owner_id uuid, business_version bigint NOT NULL,
    status text NOT NULL DEFAULT 'PENDING', execution text, failure text,
    UNIQUE(reference,revision)
);
CREATE INDEX approval_queue ON workflow.requests(status,role,scope,deadline);
CREATE INDEX my_requests ON workflow.requests(requester,submitted);

CREATE TABLE workflow.events (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    request_id uuid NOT NULL REFERENCES workflow.requests, task text NOT NULL, node text NOT NULL,
    actor uuid NOT NULL, action text NOT NULL, recipient uuid, reason text,
    recorded timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE UNIQUE INDEX one_review ON workflow.events(task) WHERE action IN ('APPROVE','REJECT');

-- Reuse the same evidence projection for new submissions and pre-existing pending work.
CREATE VIEW workflow.sources AS
SELECT s.id AS reference,1 AS revision,'APPOINTMENT' AS kind,s.submitted_by AS maker,
    s.submitted_by AS requester,s.branch_id AS branch,NULL::uuid AS subject,
    concat_ws(' / ',s.first_name,s.last_name,s.email,s.role_code,s.designation,s.joining_date,b.name) AS evidence,
    s.submitted_at AS submitted,s.submitted_at + interval '3 days' AS deadline,
    'OM' AS role,NULL::uuid AS scope,0::bigint AS business_version
FROM organization.staff_requests s LEFT JOIN organization.branches b ON b.id=s.branch_id
WHERE s.status='PENDING' AND s.role_code IN ('OM','BO','TELLER')
UNION ALL
SELECT c.id,1,'CLOSURE',c.requested_by,c.requested_by,c.branch_id,c.branch_id,
    concat_ws(' / ',b.branch_code,b.name,c.reason),c.requested_at,c.requested_at+interval '3 days',
    'OM',NULL,b.version FROM organization.branch_closures c JOIN organization.branches b ON b.id=c.branch_id
WHERE c.decision IS NULL
UNION ALL
SELECT t.id,CASE WHEN t.stage='OVERRIDE' THEN 2 ELSE 1 END,t.stage,coalesce(o.actor_id,t.requested_by),
    t.requested_by,t.source_branch_id,t.employee_id,
    concat_ws(' / ',e.employee_number,e.role_code,s.name || ' to ' || d.name,t.reason,r.reason,o.reason),
    t.requested_at,t.expires_at,CASE WHEN t.stage='DESTINATION' THEN 'BM' ELSE 'OM' END,
    CASE WHEN t.stage='DESTINATION' THEN t.destination_branch_id END,t.version
FROM organization.employee_transfers t JOIN organization.employees e ON e.id=t.employee_id
JOIN organization.branches s ON s.id=t.source_branch_id JOIN organization.branches d ON d.id=t.destination_branch_id
LEFT JOIN organization.transfer_decisions o ON o.transfer_id=t.id AND o.action='OVERRIDE'
LEFT JOIN organization.transfer_decisions r ON r.transfer_id=t.id AND r.action='REJECT' AND r.stage='DESTINATION'
WHERE t.stage IN ('DESTINATION','OPERATIONS','OVERRIDE')
UNION ALL
SELECT r.id,1,'RECOVERY',e.id,e.id,e.branch_id,e.id,
    concat_ws(' / ',e.employee_number,e.role_code,r.verification_reference,r.reason),
    r.verified_at,r.verified_at+interval '3 days',
    CASE WHEN e.role_code IN ('BO','TELLER') THEN 'BM' ELSE 'OM' END,
    CASE WHEN e.role_code IN ('BO','TELLER') THEN e.branch_id END,0
FROM organization.employee_recoveries r JOIN organization.employees e ON e.id=r.employee_id
WHERE r.approved_by IS NULL AND e.employed;

GRANT SELECT ON workflow.sources TO core_user;
GRANT SELECT,INSERT,UPDATE(definition,instance,task,node,role,scope,owner_id,business_version,status,execution,failure)
    ON workflow.requests TO core_user;
GRANT SELECT,INSERT ON workflow.events TO core_user;
