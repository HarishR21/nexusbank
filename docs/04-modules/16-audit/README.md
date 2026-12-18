# Audit management

[Module index](../README.md) | Core Banking | [Contracts and tests](../shared-contracts/reporting-audit.md) | [Audit requirements](../15-reporting/README.md#fr-rpt-04)

Discussion 30 · [FR-RPT-04 and FR-RPT-05](../15-reporting/README.md) · [Interfaces and tests](../shared-contracts/reporting-audit.md)

Core Banking owns the consolidated audit workspace and findings. Each service records its own actions. Retrieve authorized, masked records through service interfaces or reporting projections. Preserve source service and event identity. When a source is unavailable, label the coverage gap and avoid presenting a partial search as complete.

## Evidence sources

| Source | Purpose |
|---|---|
| Business audit | Decisions, reasons, approvals, changes, sensitive access and exports |
| Security audit | Keycloak authentication events, session activity, credential changes and denied access |
| Financial ledger | Immutable balanced postings and linked reversals |
| Diagnostic logs | Technical troubleshooting and correlation of failures |

Use Spring Data auditing for mutable entity metadata and Hibernate Envers for selected revisions under [ADR 0008](../../03-architecture/decisions/0008-auditing-indexing-integrity.md). Link the business decision, revision and journal by reference as applicable. Retain business audit history indefinitely.

## Coverage and integrity

- Record login, logout, failed authentication, password and MFA changes, authorization failures and sensitive reads.
- Capture employee creation, transfer and deactivation, customer and KYC changes, account opening, freezes and closure.
- Capture financial transactions, approvals, rejections, overrides, reversals, refunds, risk decisions and policy changes.
- Capture document access, report generation and downloads, manual jobs, announcement publication, audit searches, exports and finding actions. Include auditor activity.
- Record UTC time, source service, unique event ID, actor type and ID, effective role, branch where applicable, action, resource type and ID, redacted previous and new values, outcome, reason, correlation ID and relevant request metadata including source IP when available. Identify system jobs by execution reference.
- Redact before persistence. Exclude credentials, OTPs, tokens and raw identity documents. Enforce masking again at display and export. Search by actor, resource, action, time range and correlation ID.
- Commit successful changes and business audit events atomically. Record rejected or rolled-back attempts independently after failure. Never retain a success event for a rolled-back posting. Grant runtime roles only authorized reads and inserts on audit records. Deny update, delete and truncate. Preserve original entries when appending corrections.

## Finding lifecycle

```mermaid
flowchart TD
    A[Auditor raises finding] --> B[Assign responsible BM or OM]
    B --> C[Manager investigates and submits evidence]
    C --> D{Auditor reviews}
    D -->|Insufficient| E[Return with reason]
    E --> C
    D -->|Accepted| F[Auditor closes]
    F -->|Auditor reopens with reason| B
```

An auditor records severity, affected scope, supporting references and required remediation. Assign a Branch Manager (BM) or Operations Manager (OM). Managers respond within their scope and submit protected evidence. Any change to banking records follows its normal independent approval process. Auditors cannot post corrections. Only an authorized auditor can close or reopen a finding.

Apply the [severity deadlines](../../02-requirements/business-rules.md#work-queues-and-timing) from creation. Critical findings are due in 24 hours, high in three days, medium in seven days and low in fourteen days. Escalate overdue open findings to the OM and preserve breach history. Returning evidence does not reset the deadline. Proposed reopening behavior starts a fresh deadline for a linked review cycle and retains all previous deadlines, decisions and evidence.

## Proposed storage

Use local append-only records under each service's existing [database boundary](../../03-architecture/decisions/0005-database-ownership.md). Core stores findings in its audit schema. References to another service carry source and ID without cross-database foreign keys.

```mermaid
erDiagram
    FINDINGS ||--|{ FINDING_REFERENCES : cites
    FINDINGS ||--|{ FINDING_CYCLES : tracks
    FINDING_CYCLES ||--|{ FINDING_ACTIONS : records
    FINDING_ACTIONS ||--o{ FINDING_EVIDENCE : supports
```

| Record | Principal fields and constraints |
|---|---|
| audit_events | Event fields above. Unique source and event ID in a consolidated projection. Index correlation ID and common time-range searches. |
| findings | Unique reference, auditor, scope, severity, description, responsible manager, current state and concurrency version |
| finding_references | Finding, service, resource type and reference, including relevant source audit events |
| finding_cycles | Unique finding and cycle number, opened, due, breached, escalated and closed times |
| finding_actions | Cycle, actor, action, previous and new state, reason, time and correlation ID. Append only. |
| finding_evidence | Action, version, protected object reference, submitting actor and time. Preserve superseded versions. |
