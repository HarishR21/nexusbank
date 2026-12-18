# Reporting and audit interfaces

Discussion 30 · Proposed HTTP and event contracts for [reports](../15-reporting/design.md) and [audit management](../16-audit/README.md). Use the authenticated BFF prefix `/api/v1`. Core derives identity and scope from the session and checks access at request, execution and download time.

## Portal operations

| Screen | Method and path | Result |
|---|---|---|
| Dashboard | GET /dashboard | Role-specific metrics, account and date filters, source cutoff and last refresh time |
| Account history | GET /accounts/{id}/transactions | Filtered transactions with stable cursor pagination and reference search |
| Statement library | GET /accounts/{id}/statements, POST /accounts/{id}/statements | List archived months or request a custom period. Require explicit authority for assisted access. |
| Report catalogue | GET /reports, GET /reports/{code}/rows | Authorized definitions, filters, sorted page and cutoff |
| Export queue | POST /report-runs, GET /report-runs/{id} | Accept report code, filters and format. Return a ready reference or HTTP 202 with a run ID. Reject excess scope or rows before publishing a file. |
| Downloads | GET /report-files/{id} | Check scope, retention and readiness, record the outcome and stream the private file |
| Schedule manager | GET or POST /report-schedules, PATCH /report-schedules/{id} | OM schedules predefined reports or changes timing and enabled state |
| Audit explorer | GET /audit/events | Search masked events with source coverage, correlation and cursor pagination. Audit exports use the report queue with explicit permission. |
| Findings | GET or POST /audit/findings, GET /audit/findings/{id} | Auditor creates and assigns. Authorized managers see their assigned cases and supporting references. |
| Remediation | POST /audit/findings/{id}/actions | Manager submits evidence. Auditor returns, closes or reopens with reasons. Reject stale versions with HTTP 409. |

Require an idempotency key on commands. Return the saved result for an identical replay. Reject changed content under the same key. Keep file identifiers opaque and never expose object-store credentials.

## Events

Follow [ADR 0002](../../03-architecture/decisions/0002-service-communication.md). Publish from Core's transactional outbox with event ID, schema version, occurrence time, business reference and correlation ID. Notification Service deduplicates by event, recipient and channel.

| Event | Trigger and permitted content |
|---|---|
| `statement.generated` | Monthly or requested statement stored and available. Include recipient, statement reference and period. |
| `report.ready` | Completed background export available to the requester. Include run reference and expiry. Avoid duplicate notices for statements. |
| `audit.finding.assigned` | Manager assigned or reassigned. Include finding reference, responsible recipient and deadline. |
| `audit.finding.overdue` | Escalate once per overdue cycle to OM. Include finding reference, cycle and deadline. |

Keep report contents, investigation details and evidence out of notifications. A failed upload leaves the run unavailable. Retry against the same run and verify the stored file before recording readiness.

## Acceptance scenarios

| Requirement | Verification |
|---|---|
| FR-RPT-01 | Deny cross-branch filters and downloads after reassignment. Test 1,000, 1,001, 50,000 and 50,001 matching rows independent of page size. Verify CSV formula handling, report expiry after seven days and one result per scheduled occurrence. |
| FR-RPT-02 | With ₹10,000 opening, ₹2,000 credits and ₹750 debits, verify ₹11,250 closing and every running balance. Test equal timestamps, empty periods, month boundaries, a 12-month request and an excessive range. Monthly archives survive export cleanup and account closure. |
| FR-RPT-03 | Reconcile trial totals, income and balance sheet at one cutoff. Simulate a missing ledger input and verify a discrepancy replaces final publication. Check summary refresh timestamps after a failed refresh. |
| FR-RPT-04 | Trace an override from maker through approval, posting and export by correlation ID. Verify rollback records failure only, application-role mutation attempts fail, audit reads are recorded and sensitive fields remain masked. |
| FR-RPT-05 | Deny manager closure and auditor posting. Return evidence, escalate an overdue case once, close and reopen. Verify earlier evidence, decisions and breach history survive. |
