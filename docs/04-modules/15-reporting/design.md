# Reporting and account statements

Discussion 30 · [FR-RPT-01 through FR-RPT-03](README.md) · [Interfaces and verification](../shared-contracts/reporting-audit.md)

Core Banking owns reporting. Apply the [authorization matrix](../../02-requirements/authorization-matrix.md#reports-and-visibility) to each query, aggregate, export and download. A dashboard does not expand access to the underlying records.

## Dashboards

| Audience | Content |
|---|---|
| Customer | Total and individual balance cards, monthly inflow and outflow bars, balance trend line, transaction type doughnut chart, recent activity, largest transactions and counts of pending transfers, outstanding charges and active tickets. Filter by owned account and period. |
| Teller | Active drawer balance, deposits, withdrawals, pending approvals and session status |
| Banking Officer | Assigned applications, KYC reviews, tickets and pending requests |
| Branch Manager | Branch deposits, transactions, cash position, approvals and operational performance |
| Operations Manager (OM) | Bank-wide financial overview, branch comparisons, exceptions, job failures and escalations |
| Risk Analyst | Risk distribution, alerts, held transactions, freezes and investigations |
| Auditor | Masked findings, overdue remediation, overrides requiring review and audit activity |

Use Apache ECharts for charts. Read current balances and work queues live. Refresh analytical summaries every 30 minutes and show their last successful refresh time. Keep earlier summaries visibly dated if a refresh fails.

## Predefined catalogue

| Group | Reports |
|---|---|
| Financial | Trial balance, balance sheet, income statement, general ledger, account ledger, interest accrual and payment, charges and fee income, treasury and branch cash, external settlement |
| Operations | Daily transaction summary, account opening and closure, onboarding and KYC, branch comparison, teller activity and cash reconciliation, employee activity, approval turnaround, service SLA compliance, satisfaction, failed and pending transactions |
| Risk and audit | Fraud alerts and investigations, risk distribution, frozen accounts, disputes, reversals and refunds, employee overrides, findings and remediation, failed authentication attempts |
| Technical | Batch executions, notification delivery failures, reconciliation discrepancies |

Use Spring JdbcClient with PostgreSQL views and summary tables in the existing Core database. For other services, consume authorized projections or call scoped APIs under [database ownership rules](../../03-architecture/decisions/0005-database-ownership.md). Include the source cutoff. Mark incomplete results explicitly and withhold final financial reports if required data is missing.

Compute financial reports from [posted journal lines](../06-ledger-treasury/design.md) at one consistent cutoff. Group debits and credits by ledger account. Check trial debit and credit totals agree. Calculate period income less expenses. Include the period result once in equity and verify assets equal liabilities plus equity. Open a [reconciliation case](../12-finance/design.md) on imbalance or missing entries. Preserve corrections as distinct postings.

## Generation and delivery

1. Accept predefined filters, dates, sorting and pagination. Restrict branch and customer scope before counting rows. Evaluate the entire filtered export against the [configurable defaults](../../02-requirements/business-rules.md#reporting-and-retention) independently of page size.
2. Generate up to 1,000 rows synchronously. Use Spring Batch for 1,001–50,000 rows. Reject larger exports and ask for narrower filters. Never silently truncate. Validate these thresholds on the 8 GB host.
3. Only the OM may configure daily, weekly or monthly Quartz schedules for predefined reports. Recheck authority at execution. Deduplicate by schedule and due instant. Record the original requester, filters, cutoff and actual generation time.
4. Render PDFs with JasperReports using versioned JRXML templates authored in Jaspersoft Studio. Use Apache Commons CSV for CSV exports. Neutralize formula-like untrusted text, including leading whitespace before formula markers, while preserving typed numeric values. Include generation time and applied filters in the report or associated export metadata.
5. Store completed files privately. Publish availability through [Notification Service](../14-notifications/design.md) for background work only after successful storage. Reauthorize each download, audit attempts and deny expired downloads. Remove temporary files after seven days while retaining their audit trail.

## Statements

Generate a monthly PDF per eligible account after [month-end processing](../12-finance/operations.md). Preserve it indefinitely, including after account closure. Allow custom PDF requests for up to 12 months and CSV transaction history. Apply temporary retention to custom exports. The general export cap must never cause an incomplete monthly statement. Route oversized scheduled statements to background processing with bounded reads.

Include the bank name and logo, branch, customer name, masked account, account type, period, opening and closing balances, posted dates, references, descriptions, debits, credits, running balance, totals, generation timestamp and simulation disclaimer.

Use Asia/Kolkata period boundaries. Open with the posted balance immediately before the period. Order by posting time and stable entry ID. Verify opening plus credits less debits equals closing. Show zero totals and unchanged balances for an empty period. Support reference search and date, amount, direction and type filters in transaction history. Limit branch assistance to expressly authorized requests.

## Proposed reporting schema

```mermaid
erDiagram
    REPORT_DEFINITIONS ||--o{ REPORT_SCHEDULES : schedules
    REPORT_DEFINITIONS ||--o{ REPORT_RUNS : defines
    REPORT_SCHEDULES o|--o{ REPORT_RUNS : triggers
    REPORT_RUNS ||--o{ REPORT_FILES : produces
    REPORT_FILES ||--o| MONTHLY_STATEMENTS : archives
```

| Table | Principal fields and constraints |
|---|---|
| report_definitions | Unique code and version, allowed filters, formats, template and permission |
| report_schedules | Definition, owner, scope, frequency, next due instant, enabled flag and version |
| report_runs | Definition, requester, authorized scope, filters, cutoff, format, state, count, execution reference and timestamps. Unique schedule and due instant for scheduled work. |
| report_files | Run, private object reference, format, retention class, generation and expiry times. Permanent files have no expiry. |
| monthly_statements | Unique account and period, unique file reference, opening, debit and credit totals and closing balance |
| analytical_summaries | Metric, authorized scope, time bucket, value, source cutoff and refresh time. Unique metric, scope and bucket. |
