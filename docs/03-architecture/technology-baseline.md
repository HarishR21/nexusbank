# Technology baseline

## Present in the repository

| Layer | Evidence |
|---|---|
| Java 25, Spring Boot 4.2.0, Maven, MVC, validation, JPA, Flyway, Actuator, JaCoCo | [Backend build](../../backend/pom.xml) |
| Angular 22, TypeScript 6, Customer and Employee portals | [Packages](../../frontend/package.json) and [workspace](../../frontend/angular.json) |
| PostgreSQL 17, Docker Compose, Nginx | [Compose](../../infrastructure/compose.yml) and [proxy](../../frontend/nginx.conf) |
| Jenkins and Docker image deployment | [Pipeline documentation](../jenkins.md) |

## Selected for implementation

These are design choices. Exact dependencies, compatibility and deployment costs remain to be tested.

| Capability | Selection and boundary |
|---|---|
| Identity | Keycloak with separate realms. Spring Security OAuth2 Client BFF keeps tokens server-side and uses protected browser session cookies with CSRF controls |
| Workflows | Embedded Flowable 8 BPMN for human tasks and workflow timers, DMN for risk decisions, Java and SQL for signal calculation |
| Payments | Separate Spring Boot payment simulator with callbacks, status lookup and controlled faults |
| Scheduling | Quartz for persistent schedules, Spring Batch for restartable processing |
| Messaging | Single Kafka broker initially, Spring for Apache Kafka, transactional outbox and scheduled publisher. Keep OTP delivery independent |
| Notifications | Spring Mail, configurable SMTP including Mailpit for restricted synthetic mail, Thymeleaf templates, Spring MVC SSE and Angular RxJS |
| Evidence | S3-compatible storage via AWS SDK for Java. PostgreSQL stores ownership, versions and metadata |
| Reporting | JasperReports PDFs, Apache Commons CSV and Apache ECharts visualizations |
| Audit | Explicit transactional business events, selective Hibernate Envers revisions, Keycloak security events, SLF4J and Logback for diagnostics, OpenTelemetry correlation |

## Validation backlog

- Exercise customer email OTP integration and TOTP recovery, realm isolation and immediate employee revocation. Email OTP is a simulation choice with weaker assurance than authenticator enrollment.
- Verify Flowable BPMN and DMN with the existing Spring Boot and Java versions, transaction boundaries and migration ownership.
- Test outbox recovery, duplicate consumption and simulator callback replay. A single broker provides no broker redundancy.
- Validate report rendering, Angular chart integration, object access and attachment scanning. Select the storage provider.
- Evaluate Redis, Debezium, ClamAV and Loki against measured needs. They are candidates only.
