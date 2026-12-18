# Fraud detection, investigations and disputes

Discussion 27 · Accepted business decisions for [FR-RSK-01 through FR-RSK-04](README.md). Core Banking owns risk decisions and financial dispute outcomes. See [interfaces and tests](contracts.md) for portal behavior.

## Evaluate the instruction

Java and SQL calculate signals using the [risk defaults](../../02-requirements/business-rules.md#risk-defaults). Flowable DMN applies the effective approved version, counts each enabled rule once, caps the sum at 100 and selects the action. Record the version, evaluation time, signal values, points and outcome. An Operations Manager (OM) proposes policy changes for a different OM to approve. A preview runs the same calculation without changing operational state.

Proposed counting conventions for implementation

- Use rolling windows ending at assessment time. Count the current instruction once for velocity, cumulative amount and qualifying cash activity. Combine deposits and withdrawals across the customer's accounts for the cash rule. Exclude retries of the same operation.
- Compare principal with earlier successful transactions for the same customer, operation type and direction. Exclude the candidate, fees, corrections and reversals. With fewer than five samples the pattern rule contributes zero. Compare against the unrounded mean.
- Use the existing device recognition result for interactive sessions. A scheduled job has no device signal. Treat missing required history due to a query error as an incomplete assessment and prevent execution until evaluated.

| Score | Before execution |
|---|---|
| 0–29 | Continue ordinary authorization and posting checks. |
| 30–59 | Require additional verification where applicable. Accept proof of a still-valid OTP verification bound to this exact instruction. Never consume a code twice. |
| 60–79 | Open a review and reserve outgoing funds once, including applicable fees. Keep incoming cash unposted pending review. |
| 80–100 | Block the instruction and raise a critical alert. Require a fresh instruction even if the investigation later clears the customer. |

A flagged scheduled payment requires fresh verification for that occurrence before execution. Setup OTP cannot satisfy it. Preserve the [schedule occurrence key](../09-transfers/design.md) while waiting. A failed occurrence never increases the next payment.

## Review and expiry

```mermaid
flowchart TD
    A[Held instruction] --> B[Central analyst queue]
    B --> C{Analyst decision}
    C -->|False positive| D[Recheck eligibility and remaining approvals]
    C -->|Confirmed fraud| E[Reject unsubmitted instruction]
    C -->|Escalate| F[OM review]
    F --> B
    A -->|Deadline reached| G[Expire unsubmitted instruction]
    E --> H[Release eligible reservation once]
    G --> H
```

A Risk Analyst claims an unassigned case or the OM assigns or reassigns it. Record evidence, relevant account activity, append-only notes and reasons for each decision. Use controlled messages for customer contact. Restrict investigation details to the [authorized roles](../../02-requirements/authorization-matrix.md).

The review deadline is 24 hours from the hold. Earlier operation deadlines still apply, including cash approval expiry. Check elapsed time on every decision and on restart. Serialize decisions, expiry and dispatch against the same operation. Clearance resumes outstanding checks including managerial approval. Reuse the reservation. Rejection or expiry releases only eligible unsubmitted funds and limit usage. A case may remain open after the instruction expires.

For an uncertain external payment, retain the reservation until [payment reconciliation](../09-transfers/design.md#external-payments-and-settlement) confirms the outcome. After posting, monitor patterns and open linked investigations without editing journals. Any correction requires its own approval.

## Protective freezes

Only an explicit, justified analyst action creates a temporary debit freeze for up to 24 hours. Record the case, analyst, account and expiry. Require OM approval for extension or early removal. Recheck the specific restriction and its version when applying approval. Expiry removes only that restriction. Apply all remaining [account restrictions](../05-accounts/design.md) independently.

## Disputes

A customer or authorized employee may file against a completed transaction within 90 days. Verify ownership or staff scope and allow only one active dispute per transaction. Customer Service owns the [ticket](../13-service-requests/README.md), correspondence and customer attachments. Core owns the linked dispute, investigation and correction references. Exchange stable IDs under the [database ownership rules](../../03-architecture/decisions/0005-database-ownership.md).

| Category | Responsible queue |
|---|---|
| Unauthorized activity | Central Risk Analyst |
| Incorrect transfer amount, duplicate transaction or incorrect charges | Servicing branch Banking Officer |
| Cash discrepancy | Servicing Branch Manager |
| External payment discrepancy | Operations Manager |

1. Move from submitted to assigned to investigating. Link suspected fraud to a confidential investigation.
2. Request missing information through the ticket. Resume investigation on reply. Retain evidence and internal notes separately from the customer timeline.
3. Propose a resolution or reject with a customer-safe explanation. Provide no provisional credit.
4. For a reversal, refund or settlement correction, route to the authorized maker and independent approver. The investigator cannot post funds. Remain pending until execution is confirmed. A rejected or failed correction returns to investigation.
5. Communicate the resolution or rejection and close. Reopen the original case on new evidence, preserving earlier decisions and checking for another active dispute. Check previous corrections before requesting further financial action.

## Proposed Core risk schema

```mermaid
erDiagram
    RISK_POLICIES ||--|{ RISK_RULES : defines
    RISK_POLICIES ||--o{ RISK_ASSESSMENTS : governs
    RISK_ASSESSMENTS ||--o{ RISK_SIGNALS : explains
    RISK_ASSESSMENTS ||--o| FRAUD_ALERTS : raises
    FRAUD_ALERTS o|--o| INVESTIGATIONS : initiates
    DISPUTES o|--o{ INVESTIGATIONS : links
    INVESTIGATIONS ||--o{ CASE_ENTRIES : records
    INVESTIGATIONS ||--o{ ACCOUNT_RESTRICTIONS : justifies
    DISPUTES ||--o{ DISPUTE_HISTORY : preserves
```

Use the risk schema in `nexusbank_core` and [database conventions](../../03-architecture/decisions/0006-database-conventions.md). Reuse existing account restrictions, fund holds, approval and journal records.

| Table | Key columns and constraints |
|---|---|
| risk_policies, risk_rules | Unique policy version, effective time, approval ID and score bands. Unique rule code per version with enabled flag, weight, threshold, window and sample size. |
| risk_assessments, risk_signals | Operation ID, phase, evaluation key, policy version, evaluated time, score and action. Unique evaluation key and one contribution per assessment and rule. |
| fraud_alerts | Unique assessment ID, severity, status, review deadline and hold reference where applicable. |
| investigations | Optional alert and dispute IDs, assignee, state, decision, reason, timestamps and concurrency version. |
| case_entries | Investigation ID, actor, time, kind, note or protected evidence reference. Append corrections as new entries. |
| disputes | Unique ticket ID, transaction ID, customer ID, category, queue, assignee, state, filed time and version. Enforce uniqueness on transaction ID for active states, including reopened cases. |
| dispute_history | Dispute ID, actor, time, previous and next states, reason, evidence reference, approval ID and correction reference where applicable. |
