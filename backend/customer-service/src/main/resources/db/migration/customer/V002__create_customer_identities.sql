-- Minimal ownership records. Onboarding will extend these with application details.
CREATE TABLE onboarding.applicants (
    id uuid PRIMARY KEY
);
CREATE TABLE customer.customers (
    id uuid PRIMARY KEY,
    status varchar(32) NOT NULL CHECK (status IN ('ACTIVE', 'RESTRICTED', 'CLOSED'))
);
CREATE TABLE customer.customer_identities (
    id uuid PRIMARY KEY,
    applicant_id uuid UNIQUE REFERENCES onboarding.applicants(id),
    customer_id uuid UNIQUE REFERENCES customer.customers(id),
    identity_issuer text NOT NULL,
    identity_subject text,
    digital_banking_status varchar(32) NOT NULL CHECK (digital_banking_status IN
        ('NOT_ACTIVATED', 'ACTIVATION_PENDING', 'ACTIVE', 'SUSPENDED', 'DEACTIVATED')),
    activated_at timestamptz,
    deactivated_at timestamptz,
    UNIQUE (identity_issuer, identity_subject),
    CHECK (customer_id IS NOT NULL OR (applicant_id IS NOT NULL AND digital_banking_status = 'NOT_ACTIVATED')),
    CHECK (digital_banking_status <> 'ACTIVE' OR identity_subject IS NOT NULL)
);
GRANT SELECT ON customer.customer_identities, customer.customers TO customer_user;
