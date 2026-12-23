CREATE SEQUENCE organization.branch_numbers MAXVALUE 9999 NO CYCLE;
CREATE TABLE organization.branches (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    branch_type text NOT NULL DEFAULT 'RETAIL_BRANCH' CHECK (branch_type IN ('HEAD_OFFICE','RETAIL_BRANCH')),
    branch_code varchar(4) NOT NULL UNIQUE DEFAULT lpad(nextval('organization.branch_numbers')::text,4,'0')
        CHECK (branch_code ~ '^[0-9]{4}$'),
    ifsc_code varchar(11) GENERATED ALWAYS AS
        (CASE WHEN branch_type='RETAIL_BRANCH' THEN 'NEXU000' || branch_code END) STORED UNIQUE,
    name text NOT NULL, address text NOT NULL, city text NOT NULL, state text NOT NULL, postal_code text NOT NULL,
    status text NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT','ACTIVE','SUSPENDED','CLOSING','CLOSED')),
    activated_at timestamptz, closed_at timestamptz, version bigint NOT NULL DEFAULT 0,
    CHECK ((branch_type='HEAD_OFFICE') = (branch_code='0000'))
);
INSERT INTO organization.branches(branch_type,branch_code,name,address,city,state,postal_code,status,activated_at)
VALUES ('HEAD_OFFICE','0000','Head office','','','','','ACTIVE',now());

CREATE TABLE organization.employee_assignments (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    branch_id uuid NOT NULL REFERENCES organization.branches,
    employee_id uuid NOT NULL REFERENCES organization.employees,
    manager boolean NOT NULL, reason text NOT NULL,
    assigned_by uuid NOT NULL REFERENCES organization.employees,
    started_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    ended_at timestamptz CHECK (ended_at > started_at)
);
CREATE UNIQUE INDEX one_open_assignment ON organization.employee_assignments(employee_id) WHERE ended_at IS NULL;
CREATE UNIQUE INDEX one_branch_manager ON organization.employee_assignments(branch_id) WHERE manager AND ended_at IS NULL;

-- Keep the E02 access projection and its session revocation trigger. Only assignments write it.
CREATE FUNCTION organization.project_assignment() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog AS $$
DECLARE
    unit_status text;
    role_name text;
BEGIN
    SELECT status INTO STRICT unit_status FROM organization.branches
        WHERE id=NEW.branch_id AND branch_type='RETAIL_BRANCH' FOR UPDATE;
    IF TG_OP='INSERT' THEN
        IF unit_status IN ('CLOSING','CLOSED') OR NEW.ended_at IS NOT NULL THEN
            RAISE EXCEPTION 'Branch cannot accept assignments';
        END IF;
        SELECT role_code INTO STRICT role_name FROM organization.employees
            WHERE id=NEW.employee_id AND employed AND branch_id IS NULL FOR UPDATE;
        IF role_name NOT IN ('BM','BO','TELLER') OR NEW.manager <> (role_name='BM') THEN
            RAISE EXCEPTION 'Invalid assignment role';
        END IF;
        UPDATE organization.employees SET branch_id=NEW.branch_id WHERE id=NEW.employee_id;
    ELSE
        IF OLD.ended_at IS NOT NULL OR NEW.ended_at IS NULL THEN
            RAISE EXCEPTION 'Assignment already ended';
        END IF;
        UPDATE organization.employees SET branch_id=NULL WHERE id=NEW.employee_id;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER assignment_projection AFTER INSERT OR UPDATE OF ended_at ON organization.employee_assignments
FOR EACH ROW EXECUTE FUNCTION organization.project_assignment();

CREATE TABLE organization.branch_status_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    branch_id uuid NOT NULL REFERENCES organization.branches,
    previous_status text, new_status text NOT NULL, changed_by uuid NOT NULL REFERENCES organization.employees,
    changed_at timestamptz NOT NULL DEFAULT clock_timestamp(), reason text NOT NULL,
    correlation_id uuid NOT NULL DEFAULT gen_random_uuid()
);
CREATE INDEX branch_timeline ON organization.branch_status_history(branch_id,changed_at);
GRANT USAGE ON SEQUENCE organization.branch_numbers TO core_user;
GRANT SELECT, INSERT, UPDATE(name,address,city,state,postal_code,status,activated_at,closed_at,version)
    ON organization.branches TO core_user;
GRANT SELECT, INSERT, UPDATE(ended_at) ON organization.employee_assignments TO core_user;
GRANT SELECT, INSERT ON organization.branch_status_history TO core_user;
