# ADR 0005 — Database ownership and schema organization

**Accepted for design · Discussion 19.1.** Each running environment uses one PostgreSQL instance. Each stateful service owns its database, credentials and migrations. Development and production use separate instances, volumes and secrets. The API Gateway / BFF has no dedicated relational database.

## Database boundaries

| Owner | Database | Service role | Domain schemas |
|---|---|---|---|
| Core Banking | `nexusbank_core` | `core_user` | `organization`, `banking`, `finance`, `payments`, `risk`, `workflow`, `reporting`, `audit`, `integration` |
| Customer Service | `nexusbank_customer` | `customer_user` | `customer`, `onboarding`, `service`, `audit`, `integration` |
| Notification Service | `nexusbank_notification` | `notification_user` | `notification`, `integration` |
| Payment Simulator | `nexusbank_payment` | `payment_user` | `payment`, `simulation` |
| Keycloak | `nexusbank_keycloak` | `keycloak_user` | Managed by Keycloak |

The table lists runtime roles. Use separate migration credentials for application-managed schemas as defined in [ADR 0008](0008-auditing-indexing-integrity.md#database-roles-and-immutable-records). Give each service access only to its own database. Keep related features in a domain schema. For example, `finance` groups journals, vaults, teller sessions and interest accruals. Reserve separate schemas for Flowable, Spring Batch and Quartz where supported. Confirm the migration owner and initialization order for each framework before creating its tables.

## Relationships and data ownership

- **Within a service**, enforce meaningful relationships across schemas with foreign keys. For example, an account belongs to a branch in `organization`. Preserve module boundaries by using identifiers and module interfaces across features. A foreign key grants no right to call another feature's repository.
- **Across services**, exchange stable identifiers through APIs and Kafka. Do not use cross-database foreign keys, direct queries or shared JPA entities. Customer Service owns customer identity and status. Core Banking owns branch records, account balances and the ledger.
- **Customer references** in Core Banking are a minimal local projection for lookups and reporting. Track the owning service's ID, source version and synchronization timestamp. Deduplicate messages and prevent older versions from overriding newer state. Reconcile gaps through the owner API. Validate current eligibility with the owner when stale data could change a decision.
- **First account creation** uses the approved onboarding request and its stable reference. Core can establish the local customer reference from that context before inserting the account. A delayed profile event must neither block the request nor create a second account. See the [onboarding saga](0002-service-communication.md#onboarding-saga).

## Service requests

Customer Service owns the [ticket lifecycle](../../04-modules/13-service-requests/README.md#fr-srv-02), assignment, messages, internal notes, attachment references, deadlines and feedback. The service responsible for the requested operation owns its decision and execution. For example, a fee waiver ticket links to Core Banking's approval and ledger action. Customer Service tracks the result by reference. It cannot waive a fee directly or mark an irreversible operation cancelled.

## Verification before rollout

1. Prove each role can access its own schema objects and is denied access to every other service database.
2. Apply migrations in a fresh environment and verify that an invalid local branch reference fails.
3. Deliver a customer update twice and replay an older version. Confirm that the newest state survives and a missing update can be reconciled.
4. Complete onboarding before projection delivery, replay the request and verify one account. Test ticket cancellation racing with financial execution.

[ADR 0006](0006-database-conventions.md) defines identifiers, naming and storage types. Detailed table definitions, indexes and deployment scripts remain open.
