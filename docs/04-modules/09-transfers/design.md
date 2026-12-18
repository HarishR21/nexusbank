# Beneficiaries and transfers

Discussion 26 · Accepted business design for [FR-TRF-01 through FR-TRF-05](README.md). Core Banking owns instructions, reservations, customer postings and settlement reconciliation. The [simulator](../10-payment-simulator/README.md) owns external outcomes. Schema and [interface details](../shared-contracts/payment.md) are proposed for implementation.

## Beneficiary lifecycle

1. Resolve an internal account locally or validate a fictional bank, IFSC and account through the simulator directory. Show the verified masked name. Reject unknown or inactive destinations.
2. Verify registration by OTP. Enforce unique nickname and destination per customer, including registrations in cooling. Normalize nickname case and whitespace. Identify an internal destination by account UUID and an external one by normalized IFSC and account number, preserving leading zeros.
3. Start the configured 30-second cooling period after verification. Recheck eligibility when used. Nickname edits preserve activation. Changing the destination requires fresh registration and cooling.
4. Retire removed registrations and preserve payment history. A scheduled execution referencing a removed beneficiary cannot debit the account. Own accounts and one-time payments bypass registration. One-time transfers use their own limits and OTP.

## Authorization and scheduling

Use [transfer limits](../../02-requirements/business-rules.md#payments) across the customer's accounts, counting reservations once. Display fees before authorization. Bind OTP to the approved instruction. Risk clearance does not satisfy managerial approval. Require the source BM at ₹50,000 or more. Assisted transfers always require recorded consent and independent managerial approval.

Persist one-off, daily, weekly and monthly schedules using Quartz. Allow only owned or registered destinations. Require OTP on creation and material changes. Support pause, resume, cancellation and an end date or occurrence count. A manual trigger uses the same due-occurrence key as the scheduled trigger. Reserve only when due, recheck account and beneficiary state, funds, limits and risk, and route required approvals. Record and notify failed occurrences without accumulating arrears.

For immediate internal transfers, post both customer movements in one [ledger transaction](../06-ledger-treasury/design.md). For held transfers, reuse the original reservation. Cancellation is permitted only before irreversible execution or dispatch to the external processor. Serialize cancellation against dispatch so both cannot succeed.

After downtime, mark unstarted overdue occurrences as skipped and notify the customer. Preserve their occurrence keys against manual replay. Resume already started work from its recorded state under the [recovery rules](../12-finance/operations.md).

## External payments and settlement

Fund the settlement asset with a separate balanced allocation from previously recorded opening capital. Debit the settlement asset and credit treasury cash. Use a stable allocation reference. This moves existing assets and must never create a second opening-capital entry. The initial allocation amount remains a configuration decision.

```mermaid
flowchart TD
    A[Authorized instruction] --> B[Reserve principal and fee once]
    B --> C[Submit with stable reference]
    C --> D{Payment outcome}
    D -->|Unknown or pending| E[Retain hold and inquire]
    E --> D
    D -->|Confirmed failure| F[Release hold without fee]
    D -->|Success| G[Consume hold and post customer debit once]
    G --> H{Settlement outcome}
    H -->|Confirmed| I[Clear payable against settlement asset]
    H -->|Delayed or failed| J[Keep payable open and reconcile]
    J -->|Confirmed later| I
```

Keep payment and settlement states separate. A submission acknowledgement alone cannot post a debit. For ₹10,000 plus a ₹5 fee, confirmation debits the customer liability by ₹10,005 and credits the payable by ₹10,000 and income by ₹5. Final settlement debits the payable and credits the settlement asset by ₹10,000. A failed settlement after payment success leaves the customer posting intact. No second debit, fee, automatic refund or hold release is due.

Compare Core and simulator records every five minutes and on authorized OM request. Match reference, principal, INR currency, payment outcome and settlement state. Query before taking action on a timeout. Route both callback and inquiry results through the same idempotent transition. Hold an early settlement notification for verification until payment success is established. Record contradictory outcomes for investigation. Escalate unresolved payments to the OM after three unsuccessful reconciliation cycles. Preserve evidence and require independent approval for financial corrections.

## Proposed payments schema

```mermaid
erDiagram
    BENEFICIARIES ||--o{ BENEFICIARY_HISTORY : records
    BENEFICIARIES o|--o{ TRANSFERS : identifies
    TRANSFERS ||--o{ TRANSFER_STATUS_HISTORY : records
    TRANSFERS ||--o{ TRANSFER_AUTHORIZATIONS : verifies
    TRANSFERS ||--o| FUND_HOLDS : reserves
    SCHEDULED_TRANSFERS ||--o{ SCHEDULED_TRANSFER_EXECUTIONS : produces
    SCHEDULED_TRANSFER_EXECUTIONS o|--o| TRANSFERS : initiates
    TRANSFERS ||--o| EXTERNAL_PAYMENT_REQUESTS : submits
    EXTERNAL_PAYMENT_REQUESTS ||--o{ EXTERNAL_PAYMENT_CALLBACKS : receives
```

Use [standard database types](../../03-architecture/decisions/0006-database-conventions.md). Preserve identifiers and snapshots needed for receipts independently of subsequent beneficiary edits.

| Table | Principal columns and integrity |
|---|---|
| beneficiaries | customer_id, nickname, destination_key, destination_type, verified_name_masked, status, eligible_at. Separate per-customer unique indexes on active or cooling normalized nickname and destination. |
| beneficiary_history | beneficiary_id, change_type, redacted changes, actor_id, changed_at |
| transfers | Unique reference, customer_id, source_account_id, destination reference, optional beneficiary_id, category, principal, fee, status, approval_id and authorization reference |
| transfer_status_history | transfer_id, previous_status, new_status, reason, occurred_at, correlation_id |
| transfer_authorizations | transfer_id, challenge reference, instruction fingerprint, result and consumed_at. Never persist raw codes. |
| fund_holds | Reuse the [account reservation table](../05-accounts/design.md) keyed by operation. |
| scheduled_transfers | customer_id, source and destination, amount, frequency, next_due_at, end condition, status and version |
| scheduled_transfer_executions | schedule_id, due_at, outcome, transfer_id and failure_code. Unique schedule and due instant. |
| transfer_limits | category, per_transaction, daily_total, policy_version and effective period |
| transfer_limit_usage | customer_id, category, business_date, reserved and posted totals. Unique customer, category and date. Lock before changing usage. |
| external_payment_requests | Unique transfer_id and processor reference, request fingerprint, payment_status, settlement_status, cycle_count, next_check_at and escalation reference |
| external_payment_callbacks | Unique provider event ID, request reference, event type, receipt instant, verification result and processing outcome. Deduplicate financial effects separately by operation and posting purpose. |
