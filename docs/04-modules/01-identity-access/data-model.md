# Identity data model

**Discussion 20.5 · Accepted for design.** The [identity requirements](README.md) define the behavior. These tables describe the intended schema. The [Customer Service V002 migration](../../../backend/customer-service/src/main/resources/db/migration/customer/V002__create_customer_identities.sql) adds the issuer and subject mapping and minimal owner tables. Full onboarding data, employee mappings and invitation records remain pending.

## Customer Service

One applicant can submit multiple applications over time. Keep a stable applicant record across rejections and reapplications. On approval, attach the confirmed customer to the same login. A customer onboarded at a branch can exist without an identity row until activation starts.

```mermaid
erDiagram
    APPLICANTS ||--o{ APPLICATIONS : submits
    APPLICANTS o|--o| CUSTOMER_IDENTITIES : uses
    CUSTOMERS o|--o| CUSTOMER_IDENTITIES : activates
    CUSTOMER_IDENTITIES ||--o{ CUSTOMER_INVITATIONS : receives
```

### customer.customer_identities

| Column | Type | Constraint or purpose |
|---|---|---|
| id | uuid | Primary key |
| applicant_id | uuid | Nullable unique local FK to onboarding.applicants |
| customer_id | uuid | Nullable unique local FK to customer.customers |
| identity_issuer | text | Expected customer realm issuer |
| identity_subject | text | Provider subject once provisioned |
| digital_banking_status | varchar(32) | NOT_ACTIVATED, ACTIVATION_PENDING, ACTIVE, SUSPENDED or DEACTIVATED |
| activated_at, deactivated_at | timestamptz | Latest applicable transition timestamps |

Require at least one owner reference. Permit both after conversion. An applicant-only login grants onboarding access with digital banking NOT_ACTIVATED. ACTIVE requires a customer and a provisioned identity. For branch customers without a mapping, display NOT_ACTIVATED. Preserve the mapping during deactivation and reuse it on reactivation.

## Core Banking

```mermaid
erDiagram
    EMPLOYEES ||--o| EMPLOYEE_IDENTITIES : uses
    EMPLOYEE_IDENTITIES ||--o{ EMPLOYEE_INVITATIONS : receives
```

### organization.employee_identities

| Column | Type | Constraint or purpose |
|---|---|---|
| id | uuid | Primary key |
| employee_id | uuid | Required unique local FK to organization.employees |
| identity_issuer | text | Expected employee realm issuer |
| identity_subject | text | Provider subject once provisioned |
| activation_status | varchar(32) | INVITATION_PENDING, ACTIVE, SUSPENDED or REVOKED |
| activated_at, revoked_at | timestamptz | Latest applicable transition timestamps |

Activate only after mandatory MFA enrollment. Employment, role and branch records stay with the employee domain. Employee-to-customer linking is [deferred under FS-15](../../01-product/future-scope.md#identity-and-access).

### Role ownership

Store one fixed role code per employee in Core Banking. Define allowed roles, permissions and their mappings in Java. Synchronize coarse roles to Keycloak while enforcing current business permissions in the owning services. No application role, permission or join tables are required.

## Activation invitations

Use the same column conventions in two independently migrated tables. `customer.customer_invitations` references `customer.customer_identities` and `organization.employee_invitations` references `organization.employee_identities`. Each foreign key stays within its service database.

| Column | Type | Constraint or purpose |
|---|---|---|
| id | uuid | Primary key |
| identity_id | uuid | Required local identity FK |
| purpose | varchar | Required activation purpose |
| status | varchar | PENDING, CONSUMED, EXPIRED, SUPERSEDED or REVOKED |
| issued_at, expires_at | timestamptz | Required. Expiry is 24 hours after issue. |
| consumed_at | timestamptz | Set only on successful consumption |
| provider_reference | varchar | Non-secret correlation reference. Never store the activation link. |

Use standard audit and version fields. A partial unique index on `(identity_id, purpose)` where `status = 'PENDING'` permits one outstanding invitation. Check expiry at consumption even if cleanup has not run. On reissue, transition the previous pending row to EXPIRED or SUPERSEDED before inserting the replacement in the same transaction. Confirm that the provider also invalidates the previous link during integration.

## Common constraints and supporting data

Both mappings use [standard audit and version fields](../../03-architecture/decisions/0006-database-conventions.md#entity-metadata). Require issuer and subject together or both absent during pending provisioning. Enforce uniqueness on the pair in each service. Use an opaque string for the provider subject. Never match accounts by mutable email. Record state transitions in business audit history.

| Data | Storage |
|---|---|
| Credentials, login MFA and recovery codes | Keycloak. No credential copies in business tables. |
| Browser sessions | Spring Session Redis. No gateway database. |
| Login history | Project identity events into each owning service's audit history. Only the last 30 days are visible to the user. Deduplicate imported events by source event ID. |
| Transaction verification | Redis holds temporary challenge state. Core Banking retains the authorization outcome and operation reference in PostgreSQL. |

Verify one identity survives repeated approval, a second customer cannot claim a linked subject, and concurrent invitation reissues leave only one usable invitation. Invitation mechanics and identity event ingestion require technical validation.
