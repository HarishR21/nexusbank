# ADR 0003 — Backend structure and local development

**Accepted for design.** Keep the five applications in [ADR 0001](0001-service-boundaries.md), including a separately deployable Notification Service. Organize each application by business feature using familiar Spring layer names. Apply domain modelling selectively.

## Build and deployment

The [Maven parent](../../../backend/pom.xml) aggregates five service modules and inherits Spring Boot dependency management. It sets the Java version and supplies JaCoCo defaults through plugin management. Each application declares its own dependencies and activates coverage and Spring Boot packaging. The Maven Wrapper and Docker build context stay at the backend root.

The following packages contain the application entry points. Core Banking retains the Compose service name `backend` while gateway routing is pending. Each application builds its own executable and Docker image. See the [standalone ports and build commands](../../backend-setup.md).

| Directory under backend | Package under tech.harishr.nexusbank | Responsibility |
|---|---|---|
| api-gateway | gateway | Portal sessions and routing |
| core-banking-service | core | Banking operations, staff, risk and reporting |
| customer-service | customer | Onboarding, KYC and customer records |
| notification-service | notification | Delivery, preferences and live updates |
| payment-simulator | simulator | External payment outcomes and callbacks |

Each application owns its Spring settings for dev, test and prod. Keep migrations, workflows, templates and other resources with the service that uses them. Build all five independently. A service must never require another application's executable JAR on its classpath.

Extract shared technical code under `backend/libraries/` as reuse emerges. The [common-web library](../../../backend/libraries/common-web) provides the shared error and diagnostics contract. Its MVC dependency is optional to keep the gateway reactive. The remaining planned libraries are `common-security`, `common-observability` and `common-testing` under the `tech.harishr.nexusbank.common` namespace. Keep testing utilities out of runtime dependencies. Each service owns its entities, repositories, permissions and domain logic. Version HTTP and event contracts as described in [ADR 0002](0002-service-communication.md).

The [Keycloak extension](../../../backend/keycloak/README.md) is built independently against the provider runtime. Keep its Java provider, realm and themes together under backend/keycloak. Compose files and test orchestration belong under infrastructure. The extension runs inside Keycloak and does not add a Spring deployment unit.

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
