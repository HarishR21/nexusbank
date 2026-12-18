# Reporting and statements

[Module index](../README.md) | Core Banking | [Design](design.md) | [Contracts and tests](../shared-contracts/reporting-audit.md) | [Audit management](../16-audit/README.md)

Explain financial results and give auditors independent oversight with traceable remediation.

[Business objective BR-RPT](../../01-product/business-requirements.md) · [Rule RULE-RPT and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> Preserve posted financial records, monthly statements and append-only business audit history indefinitely in the simulation. Mask sensitive fields. Record access to sensitive data and exports, including auditor activity.

## FR-RPT-01

Provide role-specific dashboards, predefined reports with authorized filters, dates, sorting, pagination and PDF/CSV exports. Run small requests synchronously and notify when large background exports are ready.

**AC-RPT-01** — A BM sees only their branch. A customer sees balance trends, monthly inflows and outflows, largest transactions and type breakdown for owned accounts.

## FR-RPT-02

Provide stored monthly and custom statements up to 12 months per request, including authorized branch assistance. Search by reference and filter history by date, amount, direction and type.

**AC-RPT-02** — Opening balance plus credits less debits equals closing balance. Show branch, customer, masked account, type, period, posted dates, references, descriptions, debit and credit totals, running balances and generation time.

## FR-RPT-03

Produce trial balance, balance sheet and income statement from ledger entries. Support predefined scheduled reports.

**AC-RPT-03** — For the same cutoff, trial debits equal credits and assets equal liabilities plus equity including the period result. Missing or unbalanced data raises a discrepancy.

## FR-RPT-04

Record actor, role, action, target, branch, UTC timestamp, redacted changes, result, reason, correlation ID and relevant request metadata. Separate business, security, ledger and diagnostic records.

**AC-RPT-04** — Trace an override through request, approval, execution and export. Application users cannot edit or delete audit records. No credentials or raw identity documents appear.

## FR-RPT-05

Allow auditors to raise findings with severity and references, assign a responsible manager, review evidence and close or reopen.

**AC-RPT-05** — The assignee can submit corrective evidence but cannot close the finding. The auditor can reopen without gaining posting authority.
