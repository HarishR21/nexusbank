-- Withdrawal and expiry are not checker decisions. Keep decided_by null on both.
ALTER TABLE organization.staff_requests DROP CONSTRAINT staff_requests_status_check,
    DROP CONSTRAINT staff_requests_check1,
    ADD CHECK (status IN ('PENDING','APPROVED','REJECTED','CANCELLED','EXPIRED')),
    ADD CHECK ((status IN ('APPROVED','REJECTED')) = (decided_by IS NOT NULL));
ALTER TABLE organization.branch_closures DROP CONSTRAINT branch_closures_decision_check,
    DROP CONSTRAINT branch_closures_check1,
    ADD CHECK (decision IN ('APPROVED','REJECTED','CANCELLED','EXPIRED')),
    ADD CHECK (coalesce(decision IN ('APPROVED','REJECTED'),false) = (decided_by IS NOT NULL));

ALTER TABLE workflow.requests ADD COLUMN previous_id uuid UNIQUE REFERENCES workflow.requests,
    ADD COLUMN returned_task text, ADD COLUMN reminded boolean NOT NULL DEFAULT false,
    ADD COLUMN escalated boolean NOT NULL DEFAULT false;
ALTER TABLE workflow.events ALTER COLUMN actor DROP NOT NULL;
CREATE UNIQUE INDEX one_alert_per_revision ON workflow.events(request_id,action)
    WHERE action IN ('REMINDER','ESCALATED','EXPIRED');
CREATE INDEX open_deadlines ON workflow.requests(deadline)
    WHERE task IS NOT NULL OR status='RETURNED';
GRANT UPDATE(previous_id,revision,returned_task,reminded,escalated) ON workflow.requests TO core_user;
GRANT UPDATE(designation) ON organization.staff_requests TO core_user;
GRANT UPDATE(reason) ON organization.branch_closures TO core_user;
GRANT UPDATE(expires_at) ON organization.employee_transfers TO core_user;
