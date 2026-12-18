# Account management design

Discussion 24 · Accepted for design. Core Banking owns [accounts and balances](README.md). Customer Service owns the customer relationship and service requests. The [ledger](../06-ledger-treasury/design.md) records every posted movement. See [interfaces and tests](../shared-contracts/account-ledger.md).

## Data model

```mermaid
erDiagram
    CUSTOMER_REFERENCES ||--o{ ACCOUNTS : owns
    BRANCHES ||--o{ ACCOUNTS : services
    ACCOUNTS o|--|| LEDGER_ACCOUNTS : maps_to
    ACCOUNTS ||--o{ ACCOUNT_RESTRICTIONS : carries
    ACCOUNTS ||--o{ ACCOUNT_NOMINEES : records
    ACCOUNTS ||--o{ ACCOUNT_BRANCH_HISTORY : tracks
    ACCOUNTS ||--o{ ACCOUNT_STATUS_HISTORY : tracks
    ACCOUNTS ||--o{ FUND_HOLDS : reserves
```

Use the [database conventions](../../03-architecture/decisions/0006-database-conventions.md). Each table uses a UUID key. References to Customer Service are stable identifiers. The customer reference is a local projection. Restrict detailed nominee information to authorized users.

| Table | Key business columns and constraints |
|---|---|
| banking.customer_references | Customer UUID, display reference, home branch ID, customer status, source version and last synchronization instant |
| banking.accounts | Unique immutable account number, customer ID, servicing branch ID, product, lifecycle status, primary flag, unique ledger account ID, opening request reference, opened_at, last_customer_activity_at and closed_at |
| banking.account_restrictions | Account ID, source, type (DEBIT or FULL), reason, case reference, applied_by, applied_at, expires_at, released_by and released_at |
| banking.account_nominees | Account ID, protected nominee details, relationship, approval reference and effective interval. One current nominee per account. |
| banking.account_branch_history | Account ID, servicing branch ID, approval reference and effective interval. One open interval. |
| banking.account_status_history | Account ID, prior and new state, reason, actor, UTC timestamp and correlation ID |
| payments.fund_holds | Account ID, operation reference, principal and fee in INR, state, reserved_at, resolved_at and resolution reason. One active reservation per operation. |

Use the existing account number format as an illustration only. A servicing branch change never regenerates the number. Require a unique opening request reference to make approval replay safe. Enforce at most one primary account per customer through a partial unique index. Serialize primary selection against the same customer reference, including concurrent first openings.

## Opening and servicing

1. First accounts follow the [onboarding saga](../../03-architecture/decisions/0002-service-communication.md#onboarding-saga). Additional accounts reuse verified KYC with officer review and destination manager approval.
2. Validate customer eligibility and an active retail branch. In one local transaction create the account, its zero-balance liability account and initial history. Set the first account as primary. Do not fabricate a zero-value posting.
3. Only the owner can select another primary through self-service. Verify ownership and update both flags in one transaction. A nominee change requires officer verification and servicing manager approval.
4. For branch transfers obtain source then destination approval. Recheck the original assignment, close its history interval and start the new one. Retain home branch, account number, ledger binding and original posting branches.

## Availability and restrictions

Store lifecycle as ACTIVE, DORMANT or CLOSED. Derive freeze indicators from independent restriction records. Evaluate the intersection of [customer permissions](../04-customer-management/README.md), account status and every effective restriction. Removing a risk freeze cannot lift an administrative or customer freeze. A debit freeze permits incoming credits. A full freeze blocks customer credits and debits.

The customer can request an immediate debit freeze. Ordinary release requires officer verification and branch manager approval. Apply the [risk rules](../11-risk-disputes/README.md) to protective freezes separately. Preserve holds for already submitted payments until their outcome is known. On a new restriction, recheck all unsubmitted work before execution.

The dormancy clock starts at opening and resets on successful owner-initiated transfers or verified owner cash transactions. Exclude interest, fees, logins, automatic credits and incoming third-party payments. At 12 months mark dormant. Only an approved reactivation resets dormancy.

## Closure

Check open obligations before requesting approval and again under lock at execution. Settle accrued interest exactly once through the ledger. If that creates a positive balance, keep the account open and show the residual amount for withdrawal or transfer. Resume closure after the balance returns to zero and revalidate any fresh accrual. Never discard or silently redirect funds.

Reject closure with active holds, pending settlements, outstanding charges, unresolved financial disputes, freezes or scheduled instructions. Replace a primary account if another eligible account remains. Preserve posted history and statement access after the last account closes. Customer relationship closure requires a separate decision.
