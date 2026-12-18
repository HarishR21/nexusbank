# Account management

[Module index](../README.md) | Core Banking | [Design](design.md) | [Contracts and tests](../shared-contracts/account-ledger.md)

Give customers control of multiple accounts while enforcing ownership, holds and independent restrictions.

[Business objective BR-ACC](../../01-product/business-requirements.md) · [Rule RULE-ACC and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> Savings and Current accounts open at zero, with no overdraft or minimum balance. Allow multiple accounts of either type. Available balance equals posted ledger balance minus active holds. Account number survives branch transfers.

## FR-ACC-01

Open additional accounts using existing verified KYC, officer review and destination BM approval. Default the first account to primary and allow customer selection.

**AC-ACC-01** — Opening a second Savings account at another branch leaves the home branch and existing primary unchanged.

## FR-ACC-02

Record ledger, held and available amounts. Allow immediate customer debit freeze, approved administrative restrictions and independently controlled risk freezes.

**AC-ACC-02** — With ₹50,000 posted and ₹10,000 held, a ₹40,001 withdrawal fails. Removing one restriction leaves other restrictions effective.

## FR-ACC-03

Mark accounts dormant after 12 months of customer inactivity. Require service request, officer verification and BM approval for reactivation. Support branch transfers with both managers.

**AC-ACC-03** — Changing servicing branch preserves the number and history. An incoming credit alone cannot authorize a dormant withdrawal.

## FR-ACC-04

Settle accrued interest before closure. Require zero balance, no holds, unsettled transactions, charges, affected disputes, active instructions or freezes, and BM approval.

**AC-ACC-04** — Reject closure while a hold exists. Require a replacement primary if eligible accounts remain. Closing the last account preserves profile and statement access.
