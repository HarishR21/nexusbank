# Interest, charges and reconciliation

Discussion 28 · Accepted business design for [FR-FIN-01 through FR-FIN-04](README.md). Core Banking owns calculations, obligations and reconciliation. All money movements use the [ledger posting rules](../06-ledger-treasury/design.md). See [operations](operations.md) for timing and restart behavior.

## Savings interest

1. Close each Asia/Kolkata business date from posted ledger entries through that date. Include reserved funds in the posted balance. Exclude later transactions even if the calculation runs late.
2. From opening day, use the annual rate effective on each date. An Operations Manager (OM) proposes prospective terms in the Employee Portal and a different OM approves them. Preserve the applied version. Current accounts earn no interest.
3. Calculate daily with BigDecimal using the number of days in the calendar year containing the business date. Retain 12 fractional digits using HALF_EVEN. Accrual does not increase available funds.
4. Sum the month's accruals per account and round the aggregate to paise using HALF_EVEN. Credit once on the first day of the next month. Notify after posting. Dormancy and debit freezes allow credit. A full freeze defers credit while accrual continues. Retain the original period and settle eligible deferred credits after release.
5. On [account closure](../05-accounts/design.md), settle only unpaid accruals before the final zero-balance check. Serialize closure and monthly credit against the same accrual records. A positive residual keeps the account open until withdrawn or transferred.

```text
Daily accrual = closing posted INR × annual rate as a fraction ÷ (365 or 366)
₹1,00,000 × 0.035 × 30 ÷ 365 = ₹287.67 credited
```

**Proposed journal convention.** Maintain daily precision in the accrual table. At period finalization or closure, recognize the rounded unpaid total once by debiting interest expense and crediting accrued interest payable. On eligible credit, debit that payable and credit the customer deposit liability. A deferred credit leaves its payable open. Record a zero result without creating zero-value journal lines.

## Charges

| Item | Treatment |
|---|---|
| Current maintenance | ₹100 per completed calendar month after the opening month. Assess on the first day of the following month. |
| Savings maintenance, cash deposits and withdrawals, internal transfers, statements and closure | Free |
| External transfer | ₹5 only on confirmed success under the [payment workflow](../09-transfers/design.md). Never include it in monthly billing. |

For a Current account opened on 16 January, February is the first chargeable month if the account remains open throughout February. The first assessment is due on 1 March. Preserve each month's separate obligation even if earlier fees are unpaid.

Collect outstanding fees oldest first. Lock the obligation and account, recheck restrictions and available funds, then collect the entire fee or leave it outstanding. Stop at the first unpaid item. Never spend reserved funds or overdraw. Notify when a charge becomes outstanding and when collected. Retry daily. Unpaid charges block closure.

A Banking Officer requests a waiver for an unpaid charge and an OM approves it. Serialize waiver execution with collection. If already collected, reject the waiver and require an independently approved refund linked to the original posting. Use the full reversal workflow for a standalone fee journal. A refund must never reverse unrelated transfer principal. Preserve the original obligation and decision history.

## Reconciliation

Compare like-for-like snapshots at a recorded cutoff. Keep both expected and observed values and supporting references.

| Check | Evidence |
|---|---|
| Journal integrity | Debit and credit totals by journal and currency |
| Account and hold projections | Journal-derived balance versus posted balance, active hold sum versus reserved amount |
| Teller and vault | Session close count and daily vault count versus cash journals. Flag missing counts separately. |
| External payments | Processor reference, principal, payment, settlement, payable and asset entries under [settlement recovery](../09-transfers/design.md) |
| Interest | Independently calculated accrual from effective terms and closing balance, recognized payable, deferred and credited amounts |
| Charges | Eligible periods, assessed obligations, outstanding amounts, collections, waivers and refunds versus journals |

```mermaid
flowchart LR
    A[Difference] --> B[Assign case]
    B --> C[Investigate]
    C --> D[Propose correction]
    D --> E{Independent approval}
    E -->|Rejected| C
    E -->|Approved| F[Execute once]
    F --> G{Recheck}
    G -->|Mismatch| C
    G -->|Match| H[Resolve]
```

Link recurring observations to the open case. Assign branch cash differences to the Branch Manager and bank-wide exceptions to the OM for triage. Apply the [authorization matrix](../../02-requirements/authorization-matrix.md) for the actual correction. Record evidence, reason, approval and resulting journal. Never silently overwrite balances or post an automatic adjustment. If a timing difference clears naturally, record evidence and verify it by recheck before closure.

## Proposed finance schema

Use the Core Banking finance schema and [database conventions](../../03-architecture/decisions/0006-database-conventions.md). Keep framework execution metadata separate from business records.

```mermaid
erDiagram
    ACCOUNTS ||--o{ DAILY_BALANCES : closes
    DAILY_BALANCES ||--o| INTEREST_ACCRUALS : earns
    PRODUCT_TERMS ||--o{ INTEREST_ACCRUALS : prices
    INTEREST_SETTLEMENTS o|--|{ INTEREST_ACCRUALS : groups
    ACCOUNTS ||--o{ CHARGES : incurs
    PRODUCT_TERMS ||--o{ CHARGES : determines
    CHARGES ||--o{ CHARGE_ACTIONS : records
    RECONCILIATION_RUNS ||--o{ OBSERVATIONS : finds
    RECONCILIATION_CASES o|--o{ OBSERVATIONS : tracks
    RECONCILIATION_CASES ||--o{ CASE_ACTIONS : records
```

| Table | Principal fields and constraints |
|---|---|
| product_terms | Product, term type, rate or amount, version, effective interval and approval ID. Prevent overlapping approved intervals per product and term. |
| daily_balances | Unique account and business date, closing balance, cutoff and source execution ID |
| interest_accruals | Unique daily balance ID, terms ID, divisor, numeric(28,12) amount and optional settlement ID |
| interest_settlements | Account, covered dates, rounded amount, state, unique recognition and credit journal references. Each daily accrual belongs to at most one settlement. |
| charges | Unique account, fee type and billing period, terms ID, amount, due date, state and concurrency version |
| charge_actions | Charge ID, operation key, action, reason, approval and journal references, actor and time. Unique operation key. |
| reconciliation_runs | Check type, scope, cutoff, execution ID, state and counts |
| observations | Run ID, subject, expected and observed values, evidence references and case ID |
| reconciliation_cases | Check type, subject, discrepancy key, assignee, status and version. One open case per discrepancy key. |
| case_actions | Case ID, actor, transition, reason, evidence, approval, posting and recheck references, timestamp |
