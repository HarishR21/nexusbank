ALTER TABLE organization.employees ADD COLUMN departure text CHECK (departure IN ('RESIGNED','TERMINATED'));
CREATE TABLE organization.employee_status_history (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    employee_id uuid NOT NULL REFERENCES organization.employees,
    previous_status text NOT NULL, new_status text NOT NULL,
    changed_by uuid NOT NULL REFERENCES organization.employees,
    changed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    reason text NOT NULL CHECK (length(trim(reason))>0),
    correlation_id uuid NOT NULL DEFAULT gen_random_uuid(),
    CHECK (employee_id<>changed_by)
);
CREATE INDEX employee_timeline ON organization.employee_status_history(employee_id,changed_at);
GRANT SELECT, INSERT ON organization.employee_status_history TO core_user;
GRANT UPDATE(employed,departure) ON organization.employees TO core_user;
