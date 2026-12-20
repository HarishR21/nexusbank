# Technology baseline

## Present in the repository

| Layer | Evidence |
|---|---|
| Local customer identity profile with Keycloak 26.6.4, Redis, Mailpit, Spring Security OAuth2 and Spring Session | [Local scope and verification](../../backend/keycloak/README.md) |
| Java 25, Spring Boot 4.2.1, Maven, MVC, WebFlux, validation, JPA, Flyway, Actuator, Micrometer, structured JSON request logs, JaCoCo | [Maven parent](../../backend/pom.xml), [Gateway](../../backend/api-gateway/pom.xml) and [Core Banking](../../backend/core-banking-service/pom.xml) |
| Angular 22, NgRx Signals 22, TypeScript 6, OpenAPI Generator 7.17.0 sample client, PrimeNG 22, Tailwind CSS 4, @lucide/angular, SCSS, RxJS, Vitest and Prettier across both portals | [Packages](../../frontend/package.json) and [workspace](../../frontend/angular.json) |
| PostgreSQL 17, Docker Compose, Nginx | [Compose](../../infrastructure/compose.yml) and [proxy](../../frontend/nginx.conf) |
| Jenkins and Docker image deployment | [Pipeline documentation](../jenkins.md) |

## Selected for implementation

These are design choices. Exact dependencies, compatibility and deployment costs remain to be tested.

[ADR 0001](decisions/0001-service-boundaries.md) defines five backend deployment units. Spring Modulith is planned for internal boundaries in Core Banking, including Risk and Reporting. [ADR 0002](decisions/0002-service-communication.md) defines the communication contracts and onboarding saga.

| Capability | Selection and boundary |
|---|---|
| [Backend structure](decisions/0003-backend-structure.md) | Maven multi-module monorepo, independent application images, feature packages with Spring layers and selective domain modelling |
| [Database ownership](decisions/0005-database-ownership.md) | One PostgreSQL instance per environment, separate databases and roles for stateful services, domain schemas and versioned local projections |
| [Persistence conventions](decisions/0006-database-conventions.md) | Java-generated UUID v7 keys, separate business numbers, BigDecimal amounts, UTC instants, Spring Data auditing and JPA versioning for mutable records |
| [Data access](decisions/0007-jpa-and-repositories.md) | Spring Data JPA, Specifications, projections, explicit fetch plans and Spring JdbcClient for SQL-intensive reports. Offset and cursor pagination by workload. |
| [Domain design](decisions/0004-domain-modelling.md) | Behaviour-rich JPA entities, Java record value objects, aggregates, policies and selective CQRS. Spring Modulith events within Core and transactional outbox events across services. Event sourcing is excluded. |
| Routing and clients | Spring Cloud Gateway / BFF, Spring HTTP Service Interfaces backed by RestClient, OAuth2 client credentials for machine calls, selective Resilience4j use |
| Contracts | [OpenAPI and Swagger UI for HTTP](rest-api-standard.md), Spring ProblemDetail, [AsyncAPI and repository-managed JSON Schema for Kafka](kafka-standard.md) |
| [Local deployment](local-deployment.md) | Docker Compose DNS and profiles, Nginx, Cloudflare Tunnel, Spring profiles and environment variables. Defer Eureka and Spring Cloud Config Server |
| Database tooling | Bounded HikariCP pools, Flyway, DBeaver Community on demand, EXPLAIN ANALYZE, pg_stat_statements and Datafaker |
| [Identity](../04-modules/01-identity-access/README.md#identity-architecture-and-ownership) | Keycloak with separate realms and branded hosted login pages. Spring Security OAuth2 Client BFF uses Spring Session Redis, protected browser session cookies and CSRF controls. |
| Workflows | Embedded Flowable 8 BPMN for human tasks and workflow timers, DMN for risk decisions, Java and SQL for signal calculation. Angular uses the [read-only bpmn-js viewer](../04-modules/shared-contracts/teller-approval.md#workflow-viewer) for approval progress. |
| [Payments](../04-modules/10-payment-simulator/README.md) | Independent Spring Boot simulator, fictional bank directory, REST submission, authenticated callbacks, status inquiries and selective Resilience4j controls |
| Scheduling | Quartz for persistent schedules, Spring Batch for restartable processing |
| Caching | Redis selected. Initial Spring Data Redis use case and fallback checks are [proposed here](../02-requirements/non-functional-requirements.md#redis-integration-proposal) |
| Application security | Spring method security, Jakarta Bean Validation, Java AES-GCM for simulated identity fields and Bucket4j with Redis for [application rate limits](../02-requirements/non-functional-requirements.md#configurable-simulation-limits) |
| Performance testing | Grafana k6 for manual load, peak and concurrency tests |
| [Portal UI](portal-design.md) | PrimeNG, Tailwind CSS, SCSS, Lucide Angular, Apache ECharts and shared Angular libraries. Use navy and teal for customers, slate and blue for employees. |
| [Frontend architecture](frontend-architecture.md) | Standalone components, Angular Signals, selective NgRx Signal Store, RxJS, Reactive Forms and HttpClient. Generate TypeScript Angular clients with OpenAPI Generator after compatibility checks. |
| [Migrations and initialization](decisions/0009-migrations-and-initialization.md) | Flyway SQL histories per service, PostgreSQL Testcontainers upgrade checks, idempotent application bootstrap and a separate Java Datafaker generator invoked through PowerShell. Verify Datafaker compatibility with Java 25. |
| Messaging | Single Kafka broker with KRaft initially, Spring for Apache Kafka, transactional outbox, scheduled publisher, idempotent consumers and dead-letter topics. Keep OTP delivery independent |
| [Notifications](../04-modules/14-notifications/design.md) | Spring Mail, configurable SMTP including Mailpit for restricted synthetic mail, fixed Thymeleaf templates, Quartz retries, PostgreSQL delivery history, Spring MVC SSE and Angular RxJS |
| Evidence | Self-hosted S3-compatible storage via AWS SDK for Java behind a storage interface. PostgreSQL stores ownership, versions and metadata. Provider selection pending validation. |
| [Reporting](../04-modules/15-reporting/design.md) | JasperReports PDFs from JRXML designed in Jaspersoft Studio, Apache Commons CSV, Apache ECharts, Spring JdbcClient, PostgreSQL views and summary tables, Quartz schedules and Spring Batch exports |
| [Audit](../04-modules/16-audit/README.md) | Append-only business audit events, selective Hibernate Envers revisions, Keycloak security events and consolidated oversight in Core Banking |
| [Database integrity](decisions/0008-auditing-indexing-integrity.md) | Separate runtime and migration roles, partial unique indexes, deferred journal validation, reconciliation and query analysis with EXPLAIN ANALYZE and pg_stat_statements |
| [Observability](../02-requirements/non-functional-requirements.md#146-logging-monitoring-and-observability) | SLF4J and Logback JSON logs, Actuator and Micrometer metrics. Optional Compose profiles for Prometheus and Grafana monitoring and OpenTelemetry tracing with Jaeger |

## Engineering and test tooling

The [quality requirements](../02-requirements/non-functional-requirements.md#149-code-quality-maintainability-and-testing) define test frequency, coding conventions and coverage targets. The following table distinguishes current integration from planned additions.

| Area | Tooling and purpose | Status |
|---|---|---|
| Build and coverage | Maven verification, JaCoCo, Angular CLI tests with Vitest and V8 coverage, Jenkins test reports and security scans | Configured in the [build pipeline](../../infrastructure/ci.groovy) |
| Java implementation | Lombok for boilerplate, MapStruct for compile-time DTO mapping | Planned |
| Java quality | Spotless for formatting, Checkstyle for conventions, ArchUnit for dependency rules | Configured in Maven verification |
| Backend tests | JUnit Jupiter for tests, Mockito for collaborators, AssertJ for assertions and MockMvc for request and authorization checks | Selected for Spring Boot test suites |
| Integration tests | Testcontainers for PostgreSQL, Kafka and Redis, WireMock for HTTP stubs, Awaitility for asynchronous assertions | Planned alongside existing Compose database tests |
| Portal quality | ESLint for TypeScript and Angular, Prettier for formatting | Prettier is declared. ESLint and automated checks are planned |
| [Browser and component tests](frontend-verification.md) | Angular Testing Library with Vitest, Angular HTTP testing utilities, Playwright and axe-core | Vitest is configured. The remaining test integrations are planned |
| On-demand analysis | SonarQube Community Build for static analysis and Grafana k6 for load testing | Optional local runs, no always-on service required |

## Validation backlog

Use the [incremental validation plan](technology-validation.md) to record tested versions, measurements and decisions before dependent implementation work.

See the [future-scope register](../01-product/future-scope.md) for deferred work and conditions for evaluating additional tooling.

- Verify Spring Cloud Gateway and Spring Modulith compatibility with the project build. Exercise portal sessions and SSE routing on the WebFlux gateway skeleton before enabling BFF traffic.

- Verify Angular 22 compatibility with NgRx Signal Store, OpenAPI Generator output and the shared UI stack. Test theme contrast, lazy chart loading and both production bundle budgets.
- Check Lombok and MapStruct annotation processing on Java 25 and validate test dependencies against the Spring Boot build. Verify Angular Testing Library with the project's Angular and Vitest versions.
- Exercise customer email OTP integration and TOTP recovery, realm isolation and immediate employee revocation. Email OTP is a simulation choice with weaker assurance than authenticator enrollment.
- Verify Flowable BPMN and DMN with the existing Spring Boot and Java versions, transaction boundaries and migration ownership.
- Test outbox recovery, duplicate consumption and simulator callback replay. A single broker provides no broker redundancy.
- Validate report rendering, Angular chart integration, object access and attachment scanning. Select the storage provider.
- Evaluate Debezium and ClamAV against measured needs. Defer Loki and external infrastructure alerting. Validate diagnostic retention and memory use on the local host.
