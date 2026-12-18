# Payment simulator

[Module index](../README.md) | Payment Simulator | [Contracts and tests](../shared-contracts/payment.md) | [Simulator requirements](../09-transfers/README.md#fr-trf-03)

Discussion 26 · [FR-TRF-03](../09-transfers/README.md) · [Core transfer design](../09-transfers/design.md) · [REST contracts](../shared-contracts/payment.md)

Run a separate Spring Boot application in the same environment. The simulator records external outcomes and delivers callbacks. Core Banking alone manages customer balances and settlement journals. No live payment network or second bank ledger is required.

## Fictional directory

Use the following proposed fixtures. Treat account numbers as strings. Match the bank, simulated IFSC and account together. Return a masked name only for an active match. Reject unknown or inactive destinations during verification and check again at submission.

| Bank | Simulated IFSC | Account | Masked name | State |
|---|---|---|---|---|
| Apex Bank | APEX0000001 | 9000000001 | A*** R*** | Active |
| Apex Bank | APEX0000001 | 9000000002 | D*** K*** | Active |
| Horizon Bank | HRZN0000001 | 8000000001 | M*** S*** | Active |
| Horizon Bank | HRZN0000001 | 8000000002 | N*** P*** | Active |
| Summit Bank | SUMT0000001 | 7000000001 | J*** D*** | Active |
| Summit Bank | SUMT0000001 | 7000000002 | — | Inactive |

## Scenario controls

Only an Operations Manager (OM) may select a scenario and configure delay through the Employee Portal. Audit actor, reason, prior and new settings, time and correlation ID. Proposed behavior is to target the next valid submission for a selected fixture, consume the choice atomically and revert to immediate success. Replays retrieve the original execution. Persist its settings so changes cannot alter in-flight payments.

Delayed payment defaults to five seconds and delayed settlement to 30 seconds from success. Both are configurable. Immediate outcomes still use asynchronous callbacks. Normal settlement follows a successful payment in a separate callback without intentional delay.

| Scenario | Simulator behavior | Expected Core result |
|---|---|---|
| Immediate success | Acknowledge and emit success without intentional delay | Consume the reservation once |
| Immediate failure | Emit failure without intentional delay | Release funds and charge no fee |
| Delayed success | Remain pending for the payment delay, then succeed | Retain hold until confirmed |
| Delayed failure | Remain pending for the payment delay, then fail | Release only on confirmed failure |
| Timeout | Persist acceptance, withhold the HTTP response beyond the client deadline and later succeed | Inquire by original reference and tolerate a late callback |
| Duplicate callback | Deliver the same success event twice | Return success for both deliveries and post once |
| Missing callback | Record success and suppress its payment callback | Recover by inquiry even if settlement arrives first |
| Service unavailable | Return HTTP 503 before acceptance and record the rejection for inquiry | Resolve by reference before releasing funds |
| Settlement delay | Keep settlement pending for the configured delay, then confirm | Leave payable open until confirmation |
| Settlement failure | Report failed settlement after payment success | Retain payable and flag for reconciliation |

## Failure handling

Apply Resilience4j to Core's simulator calls. Start with a three-second connection timeout and five-second response timeout. Use a count-based circuit breaker over ten calls with at least five observations, a 50% failure threshold, 30 seconds open and three half-open probes. Count transport failures and service errors separately from business declines.

Only transient status inquiry failures qualify for up to three additional attempts with exponential backoff. Stop on a definitive response or open circuit. A pending response waits for the next reconciliation cycle. Never automatically repeat an uncertain payment submission. An unknown reference alone cannot prove failure. Count one unresolved cycle per reconciliation run regardless of HTTP retry count. Escalate after three unresolved cycles as described in the [Core design](../09-transfers/design.md).

## Proposed simulator storage

Use the simulator's own database `nexusbank_payment`. Commit outcomes and pending callback deliveries together. Resume due work after restart using persisted timestamps. Keep every delivery attempt under the original event ID.

```mermaid
erDiagram
    BANKS ||--o{ BANK_ACCOUNTS : lists
    BANK_ACCOUNTS ||--o{ SIMULATION_EXECUTIONS : targets
    SIMULATION_SCENARIOS ||--o{ SIMULATION_EXECUTIONS : selects
    SIMULATION_EXECUTIONS ||--o| PAYMENT_REQUESTS : accepts
    PAYMENT_REQUESTS ||--o| PAYMENT_RESPONSES : resolves
    PAYMENT_RESPONSES ||--o| SETTLEMENTS : initiates
    PAYMENT_REQUESTS ||--o{ CALLBACK_ATTEMPTS : tracks
```

| Table | Principal fields and constraints |
|---|---|
| payment.banks | bank_id, display_name, unique simulated_ifsc, active |
| payment.bank_accounts | bank_id, account_number, masked_name, active. Unique bank and number pair. |
| simulation.simulation_scenarios | unique code, payment_delay, settlement_delay, selected_account_id, actor_id, reason, version |
| simulation.simulation_executions | unique Core reference, fingerprint, account_id, scenario_id, settings snapshot, acceptance result, started_at |
| payment.payment_requests | unique execution_id, unique processor reference, principal, currency, accepted_at, due_at |
| payment.payment_responses | unique request_id, outcome, reason_code, decided_at, unique payment event ID |
| payment.settlements | unique response_id, state, due_at, settled_at, failure_code, settlement event ID |
| payment.callback_attempts | request_id, event_id, kind, attempt_number, due_at, sent_at, HTTP result. Unique event and attempt pair. |
