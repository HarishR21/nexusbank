# Financial jobs, recovery and verification

Discussion 28 · [Finance requirements](README.md) · [Financial processing and data model](design.md)

## Execution model

Quartz persists schedules and triggers work. Spring Batch owns bulk steps, checkpoints and execution history. Begin with one batch worker and configurable chunks of 100 records for the local host. Keep short operational triggers independent of long bulk steps. Use Spring Data JPA for domain operations and Spring JDBC for bulk reads and writes. Follow [transaction boundaries](../../03-architecture/decisions/0007-jpa-and-repositories.md) and [framework schema ownership](../../03-architecture/decisions/0009-migrations-and-initialization.md).

## Processing calendar

All times use Asia/Kolkata. Scheduled times are earliest start times. A late or failed prerequisite delays dependent work. Retain actual execution timestamps in UTC.

| Frequency or start | Work and prerequisites |
|---|---|
| Every minute | Due transfers, expired approvals and restrictions. Also enforce expiry at the point of action. |
| Every five minutes | External payment and settlement reconciliation |
| Every 30 minutes | Refresh analytical summaries |
| Teller session close | Reconcile teller cash against the declared count |
| 00:05 daily | Capture previous business day's closing balances |
| 00:15 daily | Accrue Savings interest after closing balances complete |
| 00:30 daily | Detect dormancy from qualifying activity |
| 00:45 daily | Retry outstanding fees oldest first. Coordinate with monthly collection to prevent duplicate attempts. |
| 01:00 daily | Reconcile ledger, balances, holds, vault cash, interest and fees after applicable financial steps |
| First day of month | Finish prior month's last accrual, finalize interest, credit eligible accounts, process maintenance charges, then generate statements |

A recorded deferred credit or unpaid fee is a completed business outcome. A failed calculation or posting prevents the affected dependency from completing. Before monthly collection, include older obligations in the same oldest-first queue. Share the fee and processing-date attempt key with the daily retry.

## Missed work and restart

1. On startup, compare persisted successful business dates and item checkpoints with the current calendar. Start from the earliest missing eligible date. Avoid overlapping automatic and manual runs for the same job, scope and date.
2. Recover financial dates in order. Derive each close from effective ledger dates. Finish any intervening month-end steps before computing the next affected close. Preserve historical terms and distinguish the effective business date from the actual posting instant.
3. Resume interrupted work from committed checkpoints. Use stable business keys for each account and date, charge period or posting purpose. Commit complete balanced postings, item outcomes and outbox records together. A retry after a lost acknowledgement must find the original result.
4. Skip unstarted customer transfers missed during downtime. Persist one skipped result and notification per missed occurrence. Reconcile previously dispatched instructions by their original references. Never infer payment failure from elapsed time.
5. Run reconciliation, record discrepancies and resume normal schedules. Refresh current summaries once. Process elapsed deadlines against the actual clock. Never fabricate missed physical cash counts.

For example, after closing 29 January and returning on 4 February, reconstruct 30 and 31 January, apply 1 February monthly processing, then complete the closes for 1–3 February. A second restart must leave charges, credits, statements and skipped transfers unchanged.

## Proposed portal and HTTP contracts

Use the BFF prefix `/api/v1`. Core Banking enforces [permissions](../../02-requirements/authorization-matrix.md). Require a reason, request ID and audit record for manual controls. Preserve the original business parameters on restart and link the new execution to the failed attempt.

| Screen and operation | Access and result |
|---|---|
| Job dashboard · GET /jobs, GET /jobs/{id}/executions | OM sees schedule, last and next run, recovery backlog, status, progress, processed, failed and skipped counts |
| Execution details · GET /job-executions/{id} | OM sees business date, step history, timestamps, checkpoint, sanitized errors and allowed controls |
| Manual trigger · POST /jobs/{id}/runs | OM supplies eligible date and scope. Reuse existing completed work and reject overlapping execution. |
| Execution controls · POST /job-executions/{id}/{action} | OM can pause eligible jobs at a safe checkpoint, resume paused work or restart failed work. Reject invalid transitions. |
| Product terms · GET or POST /finance/terms | OM views versions or proposes future terms. Activate only after approval by a different OM. |
| Account activity · GET /accounts/{id}/charges, GET /accounts/{id}/interest | Owner or authorized staff see credited interest and charge status. Keep uncredited accrual outside available funds. |
| Charge details · POST /charges/{id}/waivers | Banking Officer sends outstanding fee and reason to OM approval. Use the linked correction workflow for collected fees. |
| Reconciliation · GET /reconciliation/cases, GET /reconciliation/cases/{id} | Branch Manager sees branch cases, OM sees bank-wide cases and authorized auditors receive masked read-only results. |
| Case actions · POST /reconciliation/cases/{id}/actions | Authorized staff assign, record evidence, propose a correction or recheck. Reject closure while the mismatch persists. |

## Proposed event contracts

Use the [transactional outbox](../../03-architecture/decisions/0002-service-communication.md) and Kafka. Include event ID, occurrence time, correlation ID and business reference. Notification Service deduplicates by event, recipient and channel.

- Use `transaction.completed` for posted credits, collections and refunds with transaction type, amount and account reference. Send one customer notification per posting.
- Use `charge.outstanding` on entry to the outstanding state. Repeated unsuccessful daily retries do not create a new obligation or duplicate notice.
- Use `finance.job.completed` and `finance.job.failed` for bulk execution outcomes with execution ID, job name, business date and counts. Route failures to the OM. Keep diagnostic details on the authorized dashboard.
- Use `transfer.skipped` for a missed occurrence with schedule ID, due instant and reason. Delivery failure cannot alter the recorded outcome.

## Acceptance and recovery tests

| Requirement | Scenario and expected result |
|---|---|
| FR-FIN-01 | ₹1,00,000 at 3.5% over 30 days in a 365-day year credits ₹287.67 even with holds. Test 366-day division, an effective rate change, opening day, dormancy and debit freeze. |
| FR-FIN-01 | Keep a fully frozen account accruing across month-end. Release later and credit each eligible period once. Race closure with monthly credit and verify no accrual is paid twice. |
| FR-FIN-02 | Opening month is exempt. With ₹60 available, leave ₹100 due and ₹60 available. Fund two outstanding months with ₹150 and collect only the older ₹100. Race an approved waiver against retry and allow one outcome. |
| FR-FIN-03 | Introduce a mismatched teller count with balanced journals. Repeated checks link to the same open case. A failed recheck keeps it open. Require approval before any adjustment. |
| FR-FIN-04 | Interrupt a 250-item job after a committed chunk, restart and verify 250 unique results. Race manual and scheduled runs. Reject unauthorized controls and verify execution history. |
| FR-FIN-04 | Replay the five missed dates across month-end twice. Verify historical balances, one credit and charge per eligible period, statement order, skipped unstarted transfers and retained uncertain holds. |
