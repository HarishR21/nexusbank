# ADR 0004 — Selective domain-driven design

**Accepted for design.** Apply domain-driven design where business rules govern valid state changes. Keep the [feature packages and Spring layers](0003-backend-structure.md) for both simple and complex features.

## Where rules belong

| Construct | Responsibility | NexusBank example |
|---|---|---|
| Entity | A JPA entity owns its identity, lifecycle and operations. Expose intentional methods for regulated state changes. | A transfer rejects approval after cancellation. |
| Value object | Represent an immutable business value with validation and value equality. Prefer Java records where suitable. | Money uses decimal arithmetic. A statement date range rejects an end before its start. |
| Aggregate | A root controls changes to related objects that must remain consistent together. Refer across boundaries by stable identifiers. | A journal entry owns its lines and can be posted only when total debits equal total credits. |
| Domain policy | Encapsulate complex rules spanning inputs that one entity cannot evaluate alone. | A transfer policy evaluates the amount, existing reservations, daily usage and effective limits. |
| Application service | Coordinate authorization, data loading, locking, domain operations, persistence and the transaction boundary. | The transfer service obtains the locks needed to evaluate available funds and commit both account movements. |

Use JPA entities as the initial domain model. Map request and response DTOs at the API boundary. Keep persistence types private to their owning feature. Introduce a separate persistence representation only when mapping constraints interfere with domain behaviour. Simple lookups need no aggregate or policy class.

## Worked example — an internal transfer

1. The application service verifies the caller, resolves the idempotency key and locks affected accounts in stable order, including protection for shared limits.
2. The policy checks the active limits and reservations. Each account enforces its restrictions. A rejected transfer cannot post money.
3. After all required decisions and revalidation, the ledger module posts a balanced journal. The transfer records completion. Journal lines, balances, transfer outcome, success audit and integration outbox entry commit together in PostgreSQL.
4. Core Banking can notify other modules through a Spring Modulith domain event such as `TransferCompletedEvent`. The outbox publisher sends the separately versioned Kafka event `transaction.completed` for consumers outside Core.

An aggregate protects local invariants. A single database transaction may coordinate multiple aggregates for an atomic posting. Never defer a required ledger leg to an asynchronous listener. Across service databases, use the [onboarding saga and recovery rules](0002-service-communication.md).

## Events and queries

- **Domain events** describe business facts inside an application. Use Spring Modulith within Core Banking. Local listeners must never publish a second copy of the integration event.
- **Integration events** expose an explicit contract with a stable event ID and minimal payload. Persist the outbox record in the transaction that changes state. Publish after commit and deduplicate consumer effects on replay.
- **Selective CQRS** separates commands from queries where a dashboard, statement or investigation benefits from a dedicated projection. Start with the owning service's database. Recheck current authoritative state when approving, reserving or posting funds.
- **Event sourcing is excluded.** Persist current domain state directly. Preserve immutable ledger entries and append-only audit records for their accounting and oversight purposes. Replaying Kafka history is unnecessary to load an account.

## Verification

Unit-test invalid transitions, monetary values, policy boundaries and unbalanced journals. Use database integration tests to check that a rollback leaves no partial movement or publishable success event. Replay a committed event and verify one notification per intended channel. Verify feature dependencies with Spring Modulith and ArchUnit.

These examples guide detailed design. Exact aggregate membership, schema mappings and contract payloads remain module-level decisions.
