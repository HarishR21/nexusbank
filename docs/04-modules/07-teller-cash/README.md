# Teller and cash management

[Module index](../README.md) | Core Banking | [Contracts and tests](../shared-contracts/teller-approval.md) | [Cash requirements](../06-ledger-treasury/README.md#fr-led-02)

Discussion 25 · Accepted workflow. The proposed Core Banking tables support [FR-LED-02 and FR-LED-03](../06-ledger-treasury/README.md). Reuse the [ledger, cash locations and movements](../06-ledger-treasury/design.md) and [approval module](../08-approvals/design.md).

## Session lifecycle

```mermaid
stateDiagram-v2
    [*] --> PendingOpening: Request opening cash
    PendingOpening --> Cancelled: Declined, expired or withdrawn
    PendingOpening --> Active: Allocation approved and received
    Active --> Closing: No unresolved operations
    Closing --> Discrepancy: Count differs
    Discrepancy --> Closing: Approved adjustment posted
    Closing --> PendingReturn: Count reconciled
    PendingReturn --> Closed: Manager confirms vault receipt
    Closed --> [*]
```

Require one opening allocation per session. Reserve the teller's session slot until cancellation or closure, including during investigation. Check the vault balance and post the vault-to-drawer journal once on confirmed receipt. Rejection leaves the vault unchanged. A login timeout or midnight does not close the session. On return, resume the outstanding session after checking employee and branch access.

## Cash operations

1. Require an active session at the teller's assigned branch. For cross-branch accounts expose only the permitted verification fields. Record the verification method, result and any supporting evidence reference. Use synthetic data only.
2. For deposits confirm the account number and account details. For withdrawals simulate identity and signature checks. An assisted transfer uses the separate officer workflow with recorded customer consent and independent approval.
3. Check account restrictions, available funds, drawer balance and [cash limits](../../02-requirements/business-rules.md#teller-cash-limits). Return excess cash to the vault with manager confirmation before accepting a deposit that would exceed capacity. Request an approved top-up before a withdrawal exceeding drawer cash.
4. Route amounts at or above the threshold to the teller's branch manager. Smaller eligible operations proceed to teller confirmation directly. Approval alone never posts a cash transaction.
5. At confirmation revalidate the session, limits, approvals and balances under lock. Post the drawer and customer lines through the ledger with one stable transaction reference. Issue a receipt only on committed success. If the response is lost, retrieve the original result before any further cash handover.

For example, a ₹4,50,000 drawer cannot take a ₹1,00,000 deposit until at least ₹50,000 returns to the vault. The deposit still requires approval. A ₹5,00,000 deposit requires an empty drawer. A ₹5,00,001 deposit is ineligible regardless of the cash returned.

## Closing and adjustments

Block closing while a transaction, movement or confirmation is unresolved. Stop accepting new cash operations as closing begins. Compare total counted cash with opening allocation plus top-ups and deposits less withdrawals and prior vault returns. No denomination tracking is required.

Record the signed variance as counted minus expected. The teller supplies a reason for any difference. The manager investigates and independently approves an adjustment. Record a shortage by debiting cash shortage expense and crediting drawer cash. For a surplus, debit drawer cash and credit the configured surplus suspense account. Rejection keeps the discrepancy open. Preserve the initial count, then reconcile again after posting. Close only after the manager confirms the vault return and the drawer balance is zero.

For a reconciled zero drawer, record the manager's closing confirmation without a zero-value movement or journal.

## Proposed finance tables

```mermaid
erDiagram
    CASH_LOCATIONS ||--o{ TELLER_SESSIONS : drawer
    TELLER_SESSIONS ||--o{ TELLER_CASH_TRANSACTIONS : processes
    TELLER_SESSIONS ||--o{ TELLER_RECONCILIATIONS : checks
    TELLER_RECONCILIATIONS ||--o| CASH_DISCREPANCIES : identifies
    CASH_DISCREPANCIES ||--o| CASH_ADJUSTMENTS : resolves
    CASH_ADJUSTMENTS o|--o| JOURNAL_ENTRIES : posts
```

Apply the [database conventions](../../03-architecture/decisions/0006-database-conventions.md). IDs are UUIDs, money uses numeric(19,2), and instants use timestamptz.

| Table | Principal columns and invariants |
|---|---|
| teller_sessions | teller_id, branch_id, drawer_id, status, opening_movement_id, return_movement_id, opened_at, closed_at. Unique teller and drawer separately across all nonterminal states. |
| teller_cash_transactions | session_id, account_id, operation_reference, type, amount, verification_method, verified_at, evidence_id, approval_id, status, confirmed_at, journal_id. Unique operation reference. Positive amounts only. |
| teller_reconciliations | session_id, attempt_number, expected_amount, counted_amount, variance, counted_by, counted_at. Unique session and attempt. Preserve earlier counts. |
| cash_discrepancies | Unique reconciliation_id, reason, status, investigator_id, investigation_notes, resolved_at. Require a nonzero variance. |
| cash_adjustments | Unique discrepancy_id, approval_id, amount, direction, journal_id, posted_at. Link each posted adjustment to one balanced journal. |

See [portal contracts and acceptance tests](../shared-contracts/teller-approval.md).
