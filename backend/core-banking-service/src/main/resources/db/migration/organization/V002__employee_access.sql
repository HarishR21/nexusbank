CREATE TABLE organization.employees (
    id uuid PRIMARY KEY,
    employee_number text GENERATED ALWAYS AS ('NB-' || upper(replace(id::text, '-', ''))) STORED UNIQUE,
    email text NOT NULL UNIQUE,
    role_code text NOT NULL,
    branch_id uuid,
    approval_id uuid NOT NULL UNIQUE,
    employed boolean NOT NULL DEFAULT true
);
CREATE TABLE organization.employee_identities (
    id uuid PRIMARY KEY,
    employee_id uuid NOT NULL UNIQUE REFERENCES organization.employees(id),
    identity_issuer text NOT NULL,
    identity_subject text NOT NULL,
    activation_status text NOT NULL CHECK (activation_status IN ('INVITATION_PENDING','ACTIVE','REVOKED','SUSPENDED')),
    activated_at timestamptz,
    revoked_at timestamptz,
    valid_after timestamptz NOT NULL DEFAULT now(),
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    UNIQUE(identity_issuer, identity_subject)
);
CREATE TABLE organization.employee_invitations (
    id uuid PRIMARY KEY,
    identity_id uuid NOT NULL REFERENCES organization.employee_identities(id),
    purpose text NOT NULL CHECK (purpose IN ('ACTIVATION','RECOVERY')),
    status text NOT NULL CHECK (status IN ('PENDING','SUPERSEDED','EXPIRED','CONSUMED','REVOKED')),
    issued_at timestamptz NOT NULL DEFAULT now(),
    expires_at timestamptz NOT NULL DEFAULT now() + interval '24 hours',
    consumed_at timestamptz,
    provider_reference text NOT NULL,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    version bigint NOT NULL DEFAULT 0,
    CHECK ((status='CONSUMED') = (consumed_at IS NOT NULL))
);
CREATE UNIQUE INDEX pending_employee_invitation ON organization.employee_invitations(identity_id,purpose)
    WHERE status='PENDING';
CREATE TABLE organization.employee_recoveries (
    id uuid PRIMARY KEY,
    employee_id uuid NOT NULL REFERENCES organization.employees(id),
    verification_reference uuid NOT NULL UNIQUE,
    reason text NOT NULL CHECK (length(trim(reason)) > 0),
    approved_by uuid REFERENCES organization.employees(id),
    approved_at timestamptz,
    CHECK (approved_by IS DISTINCT FROM employee_id)
);
GRANT SELECT ON organization.employees TO core_user;
GRANT SELECT, INSERT, UPDATE ON organization.employee_identities, organization.employee_invitations TO core_user;
GRANT SELECT, UPDATE (approved_by, approved_at) ON organization.employee_recoveries TO core_user;
