# Customer data model

Discussion 23 · Proposed tables in the Customer Service database, schema `customer`. Apply [UUID, time and auditing conventions](../../03-architecture/decisions/0006-database-conventions.md) and [identity lifecycle rules](../01-identity-access/data-model.md). Each table has a UUID primary key. Branch and employee IDs reference Core Banking through service contracts.

```mermaid
erDiagram
    CUSTOMERS ||--|{ CUSTOMER_CONTACTS : registers
    CUSTOMERS ||--|{ CUSTOMER_ADDRESSES : maintains
    CUSTOMERS ||--o| CUSTOMER_IDENTITIES : activates
    CUSTOMER_IDENTITIES ||--o{ CUSTOMER_INVITATIONS : receives
    CUSTOMERS ||--o{ CUSTOMER_DOCUMENTS : supplies
    CUSTOMERS ||--o| CUSTOMER_PREFERENCES : selects
    CUSTOMERS ||--|{ CUSTOMER_STATUS_HISTORY : transitions
    CUSTOMERS ||--|{ CUSTOMER_BRANCH_HISTORY : assigned
```

| Table | Principal fields and constraints |
|---|---|
| customers | Immutable unique `customer_number varchar(10)` of ten digits, approved name fields, birth date, gender, nationality, marital status, parent name, occupation, income range, funds source, encrypted PAN and Aadhaar, unique keyed PAN lookup, `home_branch_id uuid`, `status varchar`, optional `closed_at timestamptz` |
| customer_contacts | `customer_id uuid`, `kind varchar` (EMAIL or MOBILE), normalized value and verification time. Unique customer and kind, plus unique kind and normalized value across customers. |
| customer_addresses | `customer_id uuid`, address kind, address lines, city, state, postal code and country. Unique customer and kind. Store a permanent address and a separate communication row only when different. |
| customer_identities | Optional login mapping. Preserve the applicant association after conversion. |
| customer_invitations | Activation and reissue history, as defined in the identity model. |
| customer_documents | `customer_id uuid`, document type, version, private object reference, optional original KYC document ID and effective time. Unique customer, type and version. Preserve earlier evidence. |
| customer_preferences | Unique `customer_id uuid`, communication-address reuse flag and profile display preferences. Notification delivery choices remain with Notification Service. |
| customer_status_history | Customer ID, previous and new status, reason, actor, approval reference where required, effective time and correlation ID. Append-only. |
| customer_branch_history | Customer ID, branch ID, start and optional end instants, change reason and approval reference. One open interval per customer. |

Create both required contact rows with the customer. Stage replacements in the verification workflow until approved. A failed uniqueness check leaves the current contact unchanged. Protect original and revised sensitive fields. Use Envers selectively for approved profile edits and business audit for the action, reason and outcome.

During onboarding, the execution record gates access until account confirmation. A pending execution never grants active banking privileges. Store onboarding evidence by reference without copying files. Index the status and branch histories by customer and time. Validate query plans against the standard dataset.
