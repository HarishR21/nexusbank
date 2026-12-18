# Payment interfaces and verification

Discussion 26 · Proposed contracts for [transfers](../09-transfers/design.md) and the [simulator](../10-payment-simulator/README.md). Follow [ADR 0002](../../03-architecture/decisions/0002-service-communication.md) for REST, event delivery and service authentication.

## Portal routes and screens

Use the BFF prefix `/api/v1`. Derive customer identity from the session. Check ownership, employee authority and branch scope in Core. For money movements, bind an idempotency key to the caller and instruction. Replay the saved result for the same request and reject changed content with HTTP 409.

| Screen | Method and path | Behavior |
|---|---|---|
| Beneficiaries | POST /beneficiaries/verify, POST /beneficiaries, GET /beneficiaries | Show masked verification, require registration OTP and display cooling expiry |
| Beneficiary details | PATCH or DELETE /beneficiaries/{id} | Rename or retire and identify affected schedules |
| Transfer confirmation | POST /transfers/quote, POST /transfers | Show destination, principal, fee and total. Revalidate on submission and return reference and next required action |
| Assisted transfer | POST /assisted-transfers | Authorized staff record customer consent and request independent approval |
| Transfer activity | GET /transfers/{id}, POST /transfers/{id}/cancel | Show status and permitted actions. Refuse cancellation once dispatched |
| Scheduled payments | GET or POST /transfer-schedules, PATCH /transfer-schedules/{id} | List, create or amend instructions and show next due time |
| Schedule details | POST /transfer-schedules/{id}/{action} | Authorize pause, resume, cancel or run-due and show occurrence results |
| Transaction details | GET /transactions/{id}/receipt | Return a JasperReports PDF for an authorized completed cash or transfer transaction |
| Payment operations | GET /payments/exceptions, POST /payments/{reference}/reconcile | OM reviews differences and requests an audited inquiry with reason and evidence |
| Simulator controls | GET or PUT /simulation/settings | OM views or changes scenario, target and delays with a recorded reason |

Receipts show reference, date and time, masked accounts where applicable, principal, charges, description and status. Generate from the committed transaction snapshot. Restrict access on every download.

## Private REST contracts

Use `/internal/v1` on the receiving service. Require Keycloak OAuth2 client credentials, endpoint-specific permission and request integrity verification. For controls also verify delegated OM authority. Proposed integrity checks bind method, path, timestamp, request identifier and body digest to a signature. Reject invalid requests before processing. Authenticate each redelivery with a fresh request identifier and retain the business event ID.

| Receiver | Operation | Request and result |
|---|---|---|
| Simulator | POST /directory/verify | Bank, IFSC and account number return eligibility and masked name |
| Simulator | POST /payments | Core reference, verified destination, INR principal and currency. HTTP 202 returns both references and acceptance status. Exclude Core fees. |
| Simulator | GET /payments/{coreReference} | Return both references when available, amount, currency, payment and settlement states, reason codes and decision times |
| Simulator | GET or PUT /simulation/settings | Read or update the scenario selection with OM context and expected version |
| Core | POST /callbacks/payments | Payment event with SUCCESS or FAILED and optional reason |
| Core | POST /callbacks/settlements | Separate settlement event with SETTLED or FAILED and optional reason |

Persist the Core reference before dispatch. Match the immutable instruction on replay. Reject a reused reference with different content. Both callbacks carry event ID, Core and processor references, principal, currency, occurrence time and correlation ID. Acknowledge with HTTP 204 after durable receipt, including a verified duplicate. Preserve unmatched, early or conflicting evidence for reconciliation without posting. If acceptance was lost, verify the processor reference through inquiry before applying an outcome.

Serialize callback and inquiry processing per instruction. Enforce a unique journal per transfer and posting purpose even when two sources report the same outcome with different IDs. Publish `transaction.completed` or `transaction.failed` through Core's outbox on the corresponding final payment transition. Notification Service deduplicates by event ID. Settlement and timeout alone produce neither customer outcome.

## Acceptance checks

| Requirement | Verification |
|---|---|
| FR-TRF-01 | Race two registrations with the same normalized nickname or destination. Only one succeeds. Reject inactive fixtures and payments before cooling ends. Preserve history after removal. |
| FR-TRF-02 | Race debits across two accounts near the daily limit. Include existing holds. Verify ₹50,000 still requires source BM approval after risk clearance. Roll back both legs on an internal posting failure. |
| FR-TRF-03 | Run all ten [scenarios](../10-payment-simulator/README.md). Verify a ₹10,005 hold for ₹10,000 principal, one fee on success and no fee on failure. Race inquiry with duplicate delivery and restart before settlement. Check one customer posting and at most one settlement posting. |
| FR-TRF-03 | Reject invalid signatures and unauthorized controls. Quarantine mismatched amounts. Verify an open circuit preserves unresolved holds and three unsuccessful cycles escalate once to the OM. |
| FR-TRF-04 | Race Quartz with run-due. Confirm one execution, skip paused instructions and notify on insufficient funds without carrying the amount forward. |
| FR-TRF-05 | Race cancellation against dispatch. Confirm only one wins. Verify receipt contents for cash and transfers and deny cross-customer access. |
