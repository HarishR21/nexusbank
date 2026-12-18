# ADR 0001 — Service boundaries

**Decision** · Adopt Option B with Risk and Reporting inside Core Banking. The five Spring Boot application skeletons are in place. Their business responsibilities and integrations below remain the target design.

## Context

The project should exercise independent deployment, service contracts, asynchronous delivery and recovery on a shared 8 GB development machine. A separate process for each business module would increase the number of applications needed to demonstrate a single transfer.

## Deployment units

| Application | Owns |
|---|---|
| API Gateway / BFF | Portal routing, browser sessions, Keycloak integration and request limits. Downstream services enforce business authorization. |
| Customer Service | Applications, KYC, customer profiles, lifecycle, digital identity links, onboarding completion and service request tickets |
| Core Banking | Organization, staff, approvals, accounts, ledger, cash, transfers, risk, disputes, reconciliation, interest, fees and reporting |
| Notification Service | Business notifications, preferences, announcements, email delivery and SSE |
| Payment Simulator | External payment outcomes, status queries and callbacks |

Both Angular portals use the gateway. Keycloak, PostgreSQL, Redis and Kafka are supporting infrastructure. [ADR 0005](0005-database-ownership.md) defines separate service databases and credentials on one PostgreSQL instance per environment. Use contracts or events for cross-service data, including customer information needed for reporting.

## Why risk stays in Core

The transfer module calls a local risk interface before execution. Risk evaluates rules and returns a decision with reasons and the applied rule version. Transfers enforce verification, holds and approval. Only the ledger posts money. Post-transaction analysis may open an investigation without changing a completed posting.

This removes a network dependency from the payment path and one JVM from local development. Risk and reporting share Core's deployment cycle and resources. Keep their interfaces explicit and forbid access to other modules' internal repositories. Revisit extraction if measured workload or release needs justify independent deployment.

## Distributed onboarding

Customer Service owns the outcome of [FR-ONB-03](../../04-modules/03-onboarding-kyc/README.md#fr-onb-03). After approval, keep onboarding pending until Core confirms first-account creation. Use a stable application reference to correlate retries. If confirmation is lost, recover the existing result before completing onboarding. One approved application must produce one customer and one first account. Neither service writes directly to the other's database.

[ADR 0002](0002-service-communication.md) defines the onboarding saga, communication contracts and recovery behavior. Notification delivery must not gate onboarding completion. Keep time-sensitive authentication codes independent of the ordinary notification queue.
