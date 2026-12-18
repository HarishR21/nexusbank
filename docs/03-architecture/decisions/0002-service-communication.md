# ADR 0002 — Inter-service communication

**Accepted for design** · Applies to the five [deployment units](0001-service-boundaries.md). Implementation and dependency compatibility checks are pending.

## Request and event boundaries

Discussion 31 defines the [REST API standard](../rest-api-standard.md) and [Kafka delivery and schema standard](../kafka-standard.md) for these boundaries.

Use REST for operations that require a direct response and Kafka for facts that other services can process independently. Each service owns its database and local transaction. A saga coordinates operations that span services. Keep remote calls outside database transactions and ledger locks.

| Caller | Destination | Contract |
|---|---|---|
| Both Angular portals | Spring Cloud Gateway / BFF | Portal session, authentication, routing and request limits |
| Gateway | Customer Service | Applications, KYC, customer profiles and service request tickets |
| Gateway | Core Banking | Staff, approvals, accounts, transfers, investigations and reports |
| Gateway | Notification Service | Preferences, history and authenticated SSE stream |
| Customer Service | Core Banking | Validate branch, request first account, retrieve the result by application reference and delegate ticket-related banking operations |
| Core Banking | Customer Service | Retrieve scoped customer information or eligibility when needed |
| Core Banking | Payment Simulator | Verify fictional destinations, submit payments, query payment and settlement by reference and relay authorized simulation controls |
| Payment Simulator | Core Banking | Deliver separate payment and settlement callbacks that tolerate retries. See [payment contracts](../../04-modules/shared-contracts/payment.md). |

Use Spring HTTP Service Interfaces backed by RestClient for synchronous service clients. Document routes, authorization, errors, idempotency and callbacks in OpenAPI with Swagger tooling. Document SSE as a streaming HTTP response. Use AsyncAPI for Kafka channels, payloads and producers.

## Business events

| Producer | Event names | Consumer and purpose |
|---|---|---|
| Customer Service | `customer.created`, `customer.profile.updated` | Core Banking updates its local customer view. Neither event initiates account creation. |
| Customer Service | `customer.onboarding.completed` | Notification Service sends the welcome message after first-account confirmation. |
| Customer Service | `ticket.updated`, `ticket.escalated` | Notification Service signals permitted timeline changes and routes escalation reminders. See [proposed event contracts](../../04-modules/shared-contracts/service-notification.md). |
| Core Banking | `account.created` | Notification Service handles account opening. Correlate first accounts with onboarding so the customer receives one welcome message. |
| Core Banking | `transaction.completed`, `transaction.failed` | Notification Service communicates confirmed outcomes. A timeout alone is not a failure. |
| Core Banking | `fraud.alert.created`, `approval.requested`, `statement.generated` | Notification Service routes alerts, tasks and availability notices to authorized recipients. |

Write the event to a transactional outbox alongside the business change. A scheduled publisher sends it to Kafka. Consumers deduplicate by stable event identity and track delivery by recipient and channel. Correlate related events by business reference even when they arrive out of order. Keep OTP delivery separate.

## Onboarding saga

```mermaid
sequenceDiagram
    participant C as Customer Service
    participant B as Core Banking
    participant K as Kafka
    participant N as Notification Service
    C->>C: Record approved application and pending customer
    C->>B: Request first account with application reference
    B->>B: Create once or retrieve existing account
    alt Confirmation received
        B-->>C: Return account reference
    else Outcome unknown
        C->>B: Query by application reference
        B-->>C: Return recorded outcome
    end
    opt Account confirmed
        C->>C: Complete onboarding and record outbox event
        C-->>K: Publish onboarding completion
        K-->>N: Deliver welcome event
    end
```

Customer Service coordinates this flow. Core accepts the approved onboarding context without waiting for a Kafka projection or calling back into the same pending operation. If the outcome remains uncertain, keep the application pending. Reuse the same reference for any safe retry. A confirmed rejection requires resolution before activation. Notification delivery never gates completion.

## Runtime and verification

- Use Docker Compose DNS, Spring profiles and environment variables. Defer Eureka and Spring Cloud Config Server. Use a single PostgreSQL instance with separate service databases and credentials locally.
- Use Keycloak OAuth2 client credentials for machine operations. For delegated requests retain the user context and enforce business permissions in the receiving service.
- Apply Resilience4j selectively at external boundaries. After an uncertain payment submission, preserve the hold and reconcile before any further submission. See the [transfer rules](../../04-modules/09-transfers/README.md).
- Propagate OpenTelemetry correlation across HTTP and Kafka. Verify one customer, one first account and one welcome message per intended channel after a lost REST response, repeated approval and out-of-order event delivery.
