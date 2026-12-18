# Onboarding and KYC data model

Discussion 22 · Proposed schema for the [approved workflow](README.md). Customer Service owns the tables below. References to Core Banking staff, branches, approvals and accounts are stable IDs without cross-database foreign keys. Follow [ADR 0006](../../03-architecture/decisions/0006-database-conventions.md) for UUID v7 primary keys, timestamps and mutable record metadata.

```mermaid
erDiagram
    APPLICANTS ||--o{ APPLICATIONS : submits
    APPLICATIONS ||--o{ APPLICATION_REVISIONS : preserves
    APPLICATIONS ||--o{ APPLICATION_ASSIGNMENTS : records
    APPLICATIONS ||--o{ APPLICATION_STATUS_HISTORY : tracks
    APPLICATIONS ||--o{ KYC_DOCUMENTS : owns
    APPLICATION_REVISIONS ||--o{ REVISION_DOCUMENTS : includes
    KYC_DOCUMENTS ||--o{ REVISION_DOCUMENTS : referenced_by
    KYC_DOCUMENTS ||--o{ DOCUMENT_VERIFICATIONS : receives
    APPLICATIONS ||--o| ONBOARDING_EXECUTIONS : starts
    ONBOARDING_EXECUTIONS o|--|| CUSTOMERS : provisions
    CUSTOMERS ||--o{ CUSTOMER_ADDRESSES : has
    APPLICANTS o|--o| CUSTOMER_IDENTITIES : uses
    CUSTOMERS o|--o| CUSTOMER_IDENTITIES : activates
```

## Tables in the onboarding schema

Each table has an `id uuid` primary key. The table lists additional business columns. Use local foreign keys for related records and string status codes with check constraints. Record immutable history with actor and UTC time.

| Table | Proposed columns | Integrity rules |
|---|---|---|
| applicants | created_at timestamptz, created_by uuid | Stable applicant across attempts. Assisted applicants need no login. |
| applications | applicant_id uuid, application_reference varchar, channel varchar, status varchar, branch_id uuid, account_type varchar, digital_access_requested boolean, last_saved_at timestamptz, submitted_at timestamptz, approval_request_id uuid | Reference is unique, formatted as APP + business year + generated sequence. Allow incomplete draft fields until submission. |
| application_revisions | application_id uuid, revision_number integer, submitted_at timestamptz, submitted_by uuid, correction_reason text | Unique application and revision number. An open draft revision is mutable until submission. Preserve submitted rows. |
| application_assignments | application_id uuid, officer_id uuid, assigned_by uuid, assigned_at timestamptz, ended_at timestamptz, reason text | One open assignment per application. End the prior assignment on reassignment. |
| kyc_documents | application_id uuid, document_type varchar, version_number integer, object_key text, content_type varchar, size_bytes bigint, uploaded_by uuid, uploaded_at timestamptz | Unique application, type and version. Use a new private object key per replacement. |
| revision_documents | revision_id uuid, document_id uuid, document_type varchar | Unique revision and type. Check that evidence belongs to the same application and matches the type. |
| document_verifications | document_id uuid, revision_id uuid, officer_id uuid, decision varchar, reason text, verified_at timestamptz | Reference the exact evidence version in the revision. Append APPROVED or REJECTED with a mandatory rejection reason. |
| application_status_history | application_id uuid, previous_status varchar, new_status varchar, changed_by uuid, changed_at timestamptz, reason text, correlation_id uuid | Append transitions, including the rejection reason and execution failures. |
| onboarding_executions | application_id uuid, approved_revision_id uuid, customer_id uuid, account_id uuid, status varchar, attempt_count integer, last_attempt_at timestamptz, failure_code varchar, completed_at timestamptz | Unique application and customer. Account reference is optional until confirmed. Persist the outcome across restarts. |

### Revision contents

Capture the [form fields](README.md#eligibility-and-application-form) as typed revision data. Use text for names and addresses, date for birth, constrained strings for categories, normalized contact strings, encrypted binary fields for synthetic identifiers, and a separate keyed PAN lookup value. Snapshot the branch, product, nominee details and digital preference submitted for review. Use the revision-to-document association to reuse unchanged files without overwriting past evidence.

### Customer schema handoff

Create one `customer.customers` row with a unique ten-digit string `customer_number`, protected identifiers, unique keyed PAN lookup and home branch reference. In the same transaction create unique normalized email and mobile records in `customer.customer_contacts`. Use a pending onboarding execution to prevent banking access before confirmation. Copy approved addresses to `customer.customer_addresses`. Preserve the [identity association](../01-identity-access/data-model.md) and original application. See the [customer data model](../04-customer-management/data-model.md).

## Constraints and concurrent operations

- Enforce one active application per applicant with a unique partial index on applicant ID covering draft, submitted, review, correction, pending approval, pending completion and resolution states. Release the slot after expiry or rejection. A completed customer cannot reapply for onboarding.
- Prevent concurrent officer claims with a unique partial index on open assignments. Verify assignment and revision before accepting a decision.
- Guard against simultaneous approvals for duplicate customers using database uniqueness in the same transaction as customer and execution creation. Resolve conflicts before calling Core Banking.
- Scope queue queries by branch, status, submission time and ID. Validate candidate indexes on realistic data before retaining them.
