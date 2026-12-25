CREATE TABLE organization.staff_requests (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    submitted_by uuid NOT NULL REFERENCES organization.employees,
    branch_id uuid REFERENCES organization.branches,
    role_code text NOT NULL CHECK (role_code IN ('BO','TELLER','BM','OM','AUDITOR','RISK_ANALYST')),
    first_name text NOT NULL, last_name text NOT NULL, email text NOT NULL,
    mobile text NOT NULL, designation text NOT NULL, joining_date date NOT NULL,
    submitted_at timestamptz NOT NULL DEFAULT now(),
    status text NOT NULL DEFAULT 'PENDING' CHECK (status IN ('PENDING','APPROVED','REJECTED')),
    decided_by uuid REFERENCES organization.employees, decided_at timestamptz, comment text,
    CHECK ((branch_id IS NOT NULL) = (role_code IN ('BO','TELLER'))),
    CHECK ((status='PENDING') = (decided_by IS NULL)),
    CHECK (status<>'REJECTED' OR nullif(trim(comment),'') IS NOT NULL),
    CHECK (role_code NOT IN ('BO','TELLER','OM') OR submitted_by IS DISTINCT FROM decided_by)
);
CREATE UNIQUE INDEX one_staff_application ON organization.staff_requests(lower(email)) WHERE status='PENDING';
CREATE INDEX staff_inbox ON organization.staff_requests(branch_id,status,submitted_at);
CREATE UNIQUE INDEX staff_email_normalized ON organization.employees(lower(email));

-- Schedule a closure blocker with the request. Approval replaces it with a live assignment.
CREATE FUNCTION organization.track_staff_request() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.branch_id IS NOT NULL THEN
        IF TG_OP='INSERT' THEN
            INSERT INTO organization.branch_obligations(branch_id,kind,reference)
            VALUES (NEW.branch_id,'PENDING_WORK',NEW.id);
        ELSE
            UPDATE organization.branch_obligations SET resolved_at=clock_timestamp()
            WHERE branch_id=NEW.branch_id AND kind='PENDING_WORK' AND reference=NEW.id;
        END IF;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER staff_request_work AFTER INSERT OR UPDATE OF status ON organization.staff_requests
FOR EACH ROW EXECUTE FUNCTION organization.track_staff_request();
GRANT SELECT, INSERT, UPDATE(status,decided_by,decided_at,comment) ON organization.staff_requests TO core_user;
GRANT INSERT(id,email,role_code,approval_id) ON organization.employees TO core_user;
