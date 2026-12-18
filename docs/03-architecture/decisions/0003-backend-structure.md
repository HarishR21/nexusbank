# ADR 0003 — Backend structure and local development

**Accepted for design.** Keep the five applications in [ADR 0001](0001-service-boundaries.md), including a separately deployable Notification Service. Organize each application by business feature using familiar Spring layer names. Apply domain modelling selectively.

## Build and deployment

The [Maven parent](../../../backend/pom.xml) aggregates [Core Banking](../../../backend/core-banking-service/pom.xml) and inherits Spring Boot dependency management. It sets the Java version and supplies JaCoCo defaults through plugin management. Core Banking declares its own dependencies and activates coverage and Spring Boot packaging. The Maven Wrapper and Docker build context stay at the backend root.

Core Banking currently retains the original application package and the Compose service name `backend`. The following table describes the target layout. Add each remaining application to the reactor as it is introduced and include its POM in the Docker build before Maven resolves the reactor. Each application builds its own executable and Docker image.

| Directory under backend | Package under tech.harishr.nexusbank | Responsibility |
|---|---|---|
| api-gateway | gateway | Portal sessions and routing |
| core-banking-service | core | Banking operations, staff, risk and reporting |
| customer-service | customer | Onboarding, KYC and customer records |
| notification-service | notification | Delivery, preferences and live updates |
| payment-simulator | simulator | External payment outcomes and callbacks |

Each application owns its Spring settings for dev, test and prod. Keep migrations, workflows, templates and other resources with the service that uses them. Build all five independently. A service must never require another application's executable JAR on its classpath.

Extract shared technical code under `backend/libraries/` as reuse emerges. The planned libraries are `common-web`, `common-security`, `common-observability` and `common-testing` under the `tech.harishr.nexusbank.common` namespace. Keep testing utilities out of runtime dependencies. Each service owns its entities, repositories, permissions and domain logic. Version HTTP and event contracts as described in [ADR 0002](0002-service-communication.md).

## Package by feature

Example layout for Core Banking under `tech.harishr.nexusbank.core` (illustrative class names)

```text
transfer/
├── package-info.java
├── TransferOperations.java
├── controller/TransferController.java
├── service/TransferService.java
├── domain/TransferPolicy.java
├── entity/Transfer.java
├── repository/TransferRepository.java
├── dto/
│   ├── request/
│   └── response/
├── mapper/TransferMapper.java
├── client/PaymentSimulatorClient.java
├── event/TransferCompletedEvent.java
└── exception/TransferRejectedException.java
```

Keep controllers thin. Services coordinate use cases and transactions. Put rules such as permitted transfer state changes close to the state they protect. Extract a policy or value object when it makes a rule easier to express and test. Add packages only when needed. Introduce interfaces for genuine contracts, without requiring a service interface and implementation pair for every class.

Use Spring Modulith to define Core Banking feature boundaries. Expose the intended public contract at the feature root or through an explicitly exported interface. For example, a transfer requests a ledger posting through the ledger module's public API. It cannot update the ledger repository directly. Verify dependency direction and prohibited access with module and ArchUnit tests.

## Development on the 8 GB host

Run one environment at a time for routine work. Start only the applications and supporting dependencies required for the task. Use test doubles for isolated checks, then exercise real service contracts in integration tests. Retain independent images and opt-in monitoring and tracing profiles. Measure memory, paging and restarts before setting JVM limits or deciding whether the full stack fits locally.
