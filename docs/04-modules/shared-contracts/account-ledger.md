# Account, ledger and treasury interfaces

Discussion 24 · Proposed contracts for [accounts](../05-accounts/design.md) and the [ledger and treasury](../06-ledger-treasury/design.md). These are design inputs for OpenAPI and AsyncAPI. No portal may submit arbitrary debit and credit lines or overwrite balances.

## Portal routes

Use the BFF prefix `/api/v1`. Apply [role and scope checks](../../02-requirements/authorization-matrix.md) to every call. Financial commands require idempotency keys. Use opaque UUIDs in routes and masked business numbers for display.

| Method and path | Access and result |
|---|---|
| GET /me/accounts | Owner's accounts with primary flag, restrictions, posted, held and available balances |
| GET /me/accounts/{id}/transactions | Owner's posted history with date filters and stable cursor |
| PUT /me/primary-account | Owner selects eligible account ID with expected version |
| POST /me/accounts/{id}/debit-freezes | Owner requests immediate freeze and receives restriction reference |
| POST /me/account-requests | Customer Service ticket for additional opening, ordinary unfreeze, dormancy reactivation, nominee update, branch transfer or closure. Return 202 and a tracking reference. |
| GET /ledger/journals/{id} | Authorized inspection with branch, case or audit scope and masking |
| POST /ledger/journals/{id}/reversal-requests | Officer or teller supplies reason. Return pending approval reference. |
| GET /treasury/positions | OM sees treasury and vault positions. BM sees only assigned branch cash. |
| POST /treasury/movements | BM requests a treasury allocation or return for the assigned vault with amount and reason |
| GET /treasury/movements/{id} | Participating managers see approval and execution separately |

Use [the first-account contract](../03-onboarding-kyc/contracts.md#internal-account-creation-contract) for onboarding. Route checker decisions through the common approval workflow. Return 403 for unauthorized operations, 409 for conflicting state or key reuse and 422 for ineligible requests. Return the original outcome on identical retries.

## Core Banking integration

Keep reserve, consume, release, post and reverse commands internal to Core. The ledger module accepts a posting reference, business purpose, authorized actor, posting date and balanced instructions. Return the committed journal reference. A repeated business reference with changed instructions is a conflict.

| Proposed event | Consumer behavior |
|---|---|
| `account.created` | Correlate first-account creation with onboarding to avoid duplicate welcome messages. |
| `account.restriction.changed`, `account.status.changed` | Notify the owner of the effective change without revealing confidential risk details. |
| `account.branch.changed` | Refresh authorized servicing views. Preserve historical statement branches. |
| `transaction.completed`, `transaction.reversed` | Deliver a receipt or reversal notice once per recipient and channel. Do not notify for every journal line. |
| `treasury.movement.executed`, `treasury.movement.failed` | Inform responsible managers of the execution outcome. |

Use the transactional outbox and stable event identity. Do not require downstream events to update balances or complete a posting.

## Screens and verification

| Requirement | Screen | Acceptance scenario |
|---|---|---|
| FR-ACC-01 | Account list and opening form | Replay initial opening and submit a second approved account. Exactly one account remains primary. |
| FR-ACC-02 | Account detail and holds | Release one of two freezes. The other still applies. Replay settlement after timeout and verify a single debit and released reservation. |
| FR-ACC-03 | Servicing and reactivation queue | At 12 months of inactivity block withdrawal. Keep account number and prior posting branch after transfer. |
| FR-ACC-04 | Closure checklist | Credit final interest once, show the remaining payout and prevent closure until balance and holds are zero. |
| FR-LED-01 | Treasury positions and allocation inbox | Replay bootstrap. Reject an over-allocation without posting. For a valid movement verify total cash is conserved. |
| FR-LED-01 | External settlement and journal view | Replay both confirmation and settlement for a ₹10,000 payment with ₹5 fee. Verify one ₹10,005 customer debit, ₹5 income, zero remaining payable for this payment and a ₹10,000 reduction in the funded settlement asset. |
| FR-LED-02 and FR-LED-03 | Cash positions | Link teller postings to an active session and verify cash against the journal. Detailed teller checks follow in Discussion 25. |
| FR-LED-04 | Journal and reversal review | Race two reversals. One compensating journal commits. The original stays unchanged. |

Use JUnit for eligibility and amount calculations, PostgreSQL Testcontainers for locks and deferred validation, MockMvc for caller scope and Playwright for customer and manager journeys. Inject a failure before commit and check that balances, journal, audit and outbox all roll back.
