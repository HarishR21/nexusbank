# Organization and employee data model

Discussion 21 · Proposed physical design for the [organization workflows](README.md). All eight tables belong to Core Banking's `organization` schema. Follow [database conventions](../../03-architecture/decisions/0006-database-conventions.md) for UUID v7 keys, string enums, audit fields and optimistic locking. This document defines the intended model ahead of migrations.

```mermaid
erDiagram
    BRANCHES ||--o{ BRANCH_STATUS_HISTORY : records
    BRANCHES ||--o{ EMPLOYEE_ASSIGNMENTS : hosts
    EMPLOYEES ||--o{ EMPLOYEE_ASSIGNMENTS : holds
    EMPLOYEES ||--o{ EMPLOYEE_STATUS_HISTORY : records
    EMPLOYEES ||--o{ EMPLOYEE_TRANSFERS : moves
    BRANCHES ||--o{ EMPLOYEE_TRANSFERS : source
    BRANCHES ||--o{ EMPLOYEE_TRANSFERS : destination
    EMPLOYEES ||--o| EMPLOYEE_IDENTITIES : uses
    EMPLOYEE_IDENTITIES ||--o{ EMPLOYEE_INVITATIONS : receives
```

Every table has an `id uuid` primary key. Fields below are required unless marked optional. Use local foreign keys for branch, employee and assignment references. Employee identities and invitations follow the [identity data model](../01-identity-access/data-model.md).

## branches

| Columns | PostgreSQL type | Rule |
|---|---|---|
| branch_code | varchar(4) | Unique, exactly four generated digits, including leading zeros |
| branch_type | varchar(24) | HEAD_OFFICE or RETAIL_BRANCH |
| name, address, city, state, postal_code | text | Branch directory details |
| ifsc_code | varchar(11) | Unique simulated code for retail branches, optional for head office |
| status | varchar(16) | DRAFT, ACTIVE, SUSPENDED, CLOSING or CLOSED |
| activated_at, closed_at | timestamptz | Optional lifecycle timestamps |

Use a partial unique index on branch type for HEAD_OFFICE and provision the first head office once. Reserve branch codes permanently. Prevent account creation at head office or an inactive branch.

## employees

| Columns | PostgreSQL type | Rule |
|---|---|---|
| employee_number | varchar(9) | Immutable unique EMP followed by six digits |
| first_name, last_name | text | Employee name |
| email, mobile | text | Required. Enforce unique normalized employee email for login. |
| photograph_document_id | uuid | Optional authorized document reference |
| joining_date | date | Employment start date |
| designation | text | Display title |
| role | varchar(32) | Immutable Java enum stored as a string with an allowed-value check |
| status | varchar(24) | PENDING_ACTIVATION, ACTIVE, SUSPENDED, RESIGNED or TERMINATED |
| employment_ended_at | timestamptz | Optional until resignation or termination |

Use the six employee roles in the [actor catalogue](../../01-product/actors-and-responsibilities.md). Keep pending and rejected creation requests in the approval workflow. Credentials belong to Keycloak.

## employee_assignments

| Columns | PostgreSQL type | Rule |
|---|---|---|
| employee_id, branch_id | uuid | Employee and organizational unit |
| appointment_type | varchar(16) | MANAGER or STAFF. Derive from role and unit, never from editable designation. |
| started_at, ended_at | timestamptz | Inclusive start, optional exclusive end after start |
| reason | text | Appointment, transfer, replacement or departure rationale |

The open assignment is the current branch. Avoid a second writable branch field on employees. Use partial unique indexes on employee ID for open assignments and branch ID for open MANAGER appointments. Validate role eligibility under lock. Stage a replacement in the workflow until ready, then switch both assignments together. An index caps appointments at one. Activation and staffing checks enforce the required minimum.

## employee_transfers

| Columns | PostgreSQL type | Rule |
|---|---|---|
| employee_id, source_assignment_id | uuid | Identify the employee and original assignment to detect stale requests |
| source_branch_id, destination_branch_id | uuid | Must differ and match the approved move |
| approval_request_id | uuid | Unique reference to the workflow and its decision history |
| reason | text | Required when submitting |
| execution_status | varchar(16) | NOT_STARTED, PROCESSING, EXECUTED or FAILED |
| executed_at, destination_assignment_id | timestamptz, uuid | Required on success, otherwise absent |

Approval status belongs to the workflow. Reject overlapping open transfer requests for the same employee. Repeated final approval must resolve to the recorded execution. Review queue indexes against the workflow query plan.

## branch_status_history and employee_status_history

Both append-only tables contain the relevant `branch_id` or `employee_id` (uuid), optional initial `previous_status`, required `new_status` (varchar), `changed_at` (timestamptz), `changed_by` (uuid), `reason` (text) and `correlation_id` (uuid). Write the transition with the state change. Use the entity ID and change time to retrieve ordered history. Corrections add a new transition.
