# 09 · Interest, charges and reconciliation

Apply product terms consistently and identify discrepancies without silent corrections.

Discussion 28 · [Interest, fees and reconciliation data](finance-design.md) · [Scheduling, recovery, interfaces and tests](finance-operations.md)

[Business objective BR-FIN](../01-product/business-requirements.md) · [Rule RULE-FIN and parameters](../02-requirements/business-rules.md) · [Access and approvals](../02-requirements/authorization-matrix.md) · [SRS](../02-requirements/software-requirements-specification.md)

> Calculate Savings accrual on daily closing ledger balance including holds, multiplied by the applicable annual rate divided by 365 or 366. Use BigDecimal, retain accrual precision and round the credit to paise using HALF_EVEN. Current accounts earn no interest.

## FR-FIN-01

Record daily accrual outside available funds. Credit monthly through balanced entries and notify the customer. Version terms prospectively.

**AC-FIN-01** — ₹1,00,000 held constant for 30 days at 3.5% in a 365-day year earns ₹287.67. Rerunning the period creates no duplicate credit.

## FR-FIN-02

Collect charges in full or record an outstanding amount, notify and retry daily. Support approved waiver and ledger refund of collected fees.

**AC-FIN-02** — With ₹60 available a ₹100 fee leaves ₹60 available and ₹100 due. After funding collect once or respect an approved waiver.

## FR-FIN-03

Compare ledger totals, balances, holds, teller and vault cash, external settlements, interest and fees. Assign discrepancies, investigate, approve corrections and recheck.

**AC-FIN-03** — A mismatch creates a traceable case. A failed recheck keeps it open.

## FR-FIN-04

Provide an OM job dashboard with schedules, progress, counts, history, failures, eligible pauses, resumes, restarts and manual triggers.

**AC-FIN-04** — Restart a failed run with completed items. No item is posted twice and the new execution is traceable.
