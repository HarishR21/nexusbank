ALTER TABLE organization.employee_identities
    ADD COLUMN session_id text,
    ADD COLUMN session_started bigint;

-- Row locking requires update privilege on at least one column. Keep staffing decisions read-only.
ALTER TABLE organization.employees ADD COLUMN version bigint NOT NULL DEFAULT 0;
GRANT UPDATE (version) ON organization.employees TO core_user;
