# Financial ledger and treasury design

Discussion 24 · Accepted for design. Core Banking owns the [ledger and cash rules](README.md). Only the ledger module posts money. Its callers supply a business operation reference and validated instructions. Teller sessions and drawer reconciliation receive a separate design in Discussion 25.

## Data model

```mermaid
erDiagram
    CHART_ACCOUNTS ||--o{ LEDGER_ACCOUNTS : classifies
    LEDGER_ACCOUNTS ||--|| LEDGER_BALANCES : summarizes
    JOURNAL_ENTRIES ||--|{ JOURNAL_LINES : contains
    LEDGER_ACCOUNTS ||--o{ JOURNAL_LINES : receives
    CASH_LOCATIONS o|--|| LEDGER_ACCOUNTS : maps_to
    CASH_MOVEMENTS o|--o| JOURNAL_ENTRIES : posts
```

Each customer account maps to one liability ledger account. Each cash location maps to one asset ledger account. Other ledger accounts, such as income and equity, require neither owner. Use [standard UUID and INR types](../../03-architecture/decisions/0006-database-conventions.md).

| Table in finance | Business columns and integrity |
|---|---|
| chart_accounts | Unique code, name, category, normal balance side and active flag. Predefined categories cover assets, liabilities, equity, income and expenses. Classify each suspense account by its purpose. |
| ledger_accounts | Chart ID, unique internal code, INR currency and lifecycle. Maintain separate Savings and Current deposit classifications. |
| ledger_balances | Unique ledger account ID, posted balance, held amount, version and latest posting reference. Only the ledger module updates this projection. |
| journal_entries | Unique posting reference, operation ID, posting purpose, posting date, posted_at, actor, correlation ID, description and optional unique reversal_of. Unique operation and posting purpose prevent replay. |
| journal_lines | Journal ID, line number, ledger account ID, DEBIT or CREDIT side, positive amount and applicable historical branch ID. Unique journal and line number. |
| cash_locations | Unique ledger account ID, type, branch ID and optional teller reference. One central treasury, one vault per retail branch and a separate balance per teller. |
| cash_movements | Source and destination locations, positive amount, request reference, approval reference, execution status and optional unique posted journal ID |

### Example posting instructions

| Business event | Debit | Credit |
|---|---|---|
| Initial capital of ₹100 crore | Treasury cash | Opening capital |
| ₹5 lakh allocated to a vault | Branch vault cash | Treasury cash |
| ₹1 lakh issued to a teller | Teller cash | Branch vault cash |
| ₹10,000 cash deposit | Teller cash | Customer deposit liability |
| ₹2,000 withdrawal | Customer deposit liability | Teller cash |
| ₹3,000 internal transfer | Sender deposit liability | Recipient deposit liability |
| Confirmed ₹10,000 external payment with ₹5 fee | Sender deposit liability ₹10,005 | External settlement payable ₹10,000 and fee income ₹5 |
| Final settlement of that payment | External settlement payable ₹10,000 | Settlement asset ₹10,000 |
| Interest accrual | Interest expense | Accrued interest payable |
| Interest credit | Accrued interest payable | Customer deposit liability |
| Service charge collection | Customer deposit liability | Service charge income |

Use distinct posting purposes for payment confirmation and final settlement. Settlement clears the payable without debiting the customer a second time. [Settlement funding and recovery](../09-transfers/design.md#external-payments-and-settlement) define when each entry posts.

## Posting and reservations

An ACTIVE hold ends once as CONSUMED on posting, RELEASED on confirmed failure or eligible cancellation, or EXPIRED when an unsubmitted approval expires. An uncertain external submission keeps its hold even if the original approval deadline passes.

1. Validate the operation identity, authorization and expected posting purpose. Resolve duplicate requests before creating financial effects.
2. Acquire affected balance locks in stable order and protect applicable shared customer limits. Recheck funds, effective restrictions and approval validity. Keep external calls outside this transaction.
3. For a reservation, persist the hold and increment the held amount together. Do not create journal lines. On confirmed failure release once. On success consume the existing hold in the same transaction as posting, without checking the reserved amount as a second new spend.
4. Validate at least two positive lines with equal debit and credit totals. Insert the journal and lines, update balance projections by normal side and commit the success audit and outbox record atomically. Enforce the [deferred database check](../../03-architecture/decisions/0008-auditing-indexing-integrity.md) at commit.
5. Reconcile posted projections to journal lines and held amounts to active holds independently. Record exceptions for review. Never silently repair a discrepancy.

For a customer deposit liability, credits increase the posted balance and debits reduce it. Derive available funds as posted minus held. With ₹50,000 posted and ₹10,005 reserved, availability is ₹39,995. Success leaves ₹39,995 posted and zero held. Failure restores ₹50,000 available. A timeout preserves the reservation.

## Treasury and corrections

Initialize capital once per bank using the bootstrap reference. An assigned Branch Manager requests a vault allocation or return. An independent Operations Manager approves. Recheck source cash and both locations at execution. Post the approved amount once or record failed execution without changing either balance. A transfer between branches requires a return to treasury followed by a separate allocation.

An officer or teller requests a full reversal with a reason. The Branch Manager independently approves. Check available funds and validate any external settlement correction before posting all original lines with inverted sides. Protect the unique original-journal reference against concurrent requests. Preserve the original journal. Reject partial and duplicate reversals.
