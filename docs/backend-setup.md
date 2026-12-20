# NexusBank backend setup

The [parent POM](../backend/pom.xml) builds five executable Spring Boot 4.2.1 applications. Run the shared Maven Wrapper from `backend/`. Each main class lives under `tech.harishr.nexusbank` in the package shown below.

| Maven module | Entry point under the base package | Standalone port | Runtime |
|---|---|---:|---|
| api-gateway | gateway.ApiGatewayApplication | 8080 | WebFlux |
| core-banking-service | core.CoreBankingApplication | 8081 | MVC with PostgreSQL |
| customer-service | customer.CustomerServiceApplication | 8082 | MVC with PostgreSQL |
| notification-service | notification.NotificationServiceApplication | 8083 | MVC with PostgreSQL |
| payment-simulator | simulator.PaymentSimulatorApplication | 8084 | MVC with PostgreSQL |

All five expose Actuator health and info. The gateway skeleton runs a reactive web server. Spring Cloud Gateway routing, BFF sessions and downstream integrations remain planned. Nginx directs requests to `backend:8081`. Local Compose publishes Core Banking on host port 8080. Stop that stack or override `SERVER_PORT` before running the gateway locally on the same host port.

## Verify all applications

Install JDK 25 and Docker with Linux containers. From the repository root in PowerShell run

```powershell
.\infrastructure\verify-backend.ps1
```

This is also the Jenkins backend test entry point. It creates an isolated PostgreSQL 17 cluster on a random loopback port, generates disposable credentials, runs Maven clean verify, restarts PostgreSQL and repeats provisioning. SQL checks verify the service connection permissions and each application's migration history before cleanup. No configured environment file or existing database is required.

## Database ownership

Each environment runs a single PostgreSQL server. The original `POSTGRES_DB` remains the administration database. [Provisioning](../infrastructure/postgres/provision.sql) adds five service databases. It leaves legacy tables in place and does not copy existing data. Reserve the following database and role names for NexusBank.

| Database | Runtime | Schema owner | Environment variable prefix |
| --- | --- | --- | --- |
| nexusbank_core | core_user | core_migrator | CORE |
| nexusbank_customer | customer_user | customer_migrator | CUSTOMER |
| nexusbank_notification | notification_user | notification_migrator | NOTIFICATION |
| nexusbank_payment | payment_user | payment_migrator | PAYMENT |
| nexusbank_keycloak | keycloak_user | keycloak_user | KEYCLOAK |

Each service database revokes the default public connection privilege and allows its own accounts. Flyway uses the migration account and stores its history in `migration.flyway_schema_history`. The application datasource uses the runtime role. The first migration grants usage on domain schemas. Grant only the required table and sequence privileges in future migrations. Follow [ADR 0009](03-architecture/decisions/0009-migrations-and-initialization.md) for naming and sequencing. Customer Service V002 adds identity and owner records. Keycloak manages its own tables in the [isolated sign-in flow](../backend/keycloak/README.md). The Gateway stores identity-profile sessions in Redis and has no relational database.

## Diagnostics and build checks

All five services use [common-web](../backend/libraries/common-web). The four MVC applications import MvcDiagnostics. The WebFlux gateway has a separate GatewayDiagnostics filter. The shared library declares MVC as optional so the gateway stays reactive.

Send one canonical UUID in `X-Correlation-ID` or let the service generate one. The response header, Problem Details body and HTTP completion log use the same ID. Use the injected internal RestClient or WebClient builder for propagation. A correlation ID carries no authorization or idempotency guarantees. Gateway routing is still pending.

With local Compose running, use a missing route to exercise the contract.

```powershell
curl.exe -i -H "X-Correlation-ID: a38c40c1-9127-4e39-82ee-9496882bd435" http://127.0.0.1:8080/api/v1/missing
```

Expect HTTP 404, application/problem+json and code API_NOT_FOUND. Inspect the corresponding JSON event for status and durationMs. Raw request paths, query strings, free-form messages and exception text are excluded. For other log events use the logger, severity and exception class to locate failures. Java container logs rotate at 10 MB with three files. Actuator exposes health and info only. Micrometer collects HTTP counts and timings in-process without a monitoring stack.

Maven verify checks Java imports, trailing whitespace and final newlines with Spotless, enforces Checkstyle rules and exercises an ArchUnit boundary with a deliberately invalid test fixture. Run `.\mvnw.cmd spotless:apply` from backend to apply formatting.

## Run one service

For a persistent local development database and a debugger on loopback, use the [IDE helper](docker-setup.md#run-one-service-with-an-ide). It builds the selected service with its library in the Maven reactor. The standalone commands below use the installed library and can instead run with disposable PostgreSQL.

Import the whole backend parent in your IDE. A reactor build with `-am` builds dependencies together. A single-module Maven launch needs the parent and shared JAR installed in the local Maven repository. From the repository root run this once and repeat after changing common-web.

```powershell
.\backend\mvnw.cmd -f backend/pom.xml -pl libraries/common-web -am install
```

If VS Code reports a missing `tech.harishr:common-web` artifact, open the repository root and run **Java: Import Java Projects into Workspace** from the Command Palette. Check that Java Projects contains `common-web` from `backend/libraries/common-web/pom.xml`. Run **Java: Reload Projects** to refresh the five service dependencies.

For a disposable standalone session, run from the repository root. The helper sets the endpoint and passwords for the duration of the command. Stop with Ctrl+C when finished.

```powershell
.\infrastructure\with-test-database.ps1 {
    $env:SPRING_PROFILES_ACTIVE = 'dev'
    .\backend\mvnw.cmd -f backend/customer-service/pom.xml spring-boot:run
}
```

For an already provisioned host, set `DB_ENDPOINT` to its host and port, e.g. `localhost:5432`, and supply only the selected service's passwords, e.g. `CUSTOMER_USER_PASSWORD` and `CUSTOMER_MIGRATOR_PASSWORD`. Set `SPRING_PROFILES_ACTIVE=dev`. Run the Maven command above without the wrapper script. The normal Compose server is accessible only on its internal network.

Check `Invoke-RestMethod http://localhost:8082/actuator/health` from another terminal. Substitute the module and port from the table above. For the gateway, run `.\backend\mvnw.cmd -f backend/api-gateway/pom.xml spring-boot:run` directly. The test profile uses an ephemeral HTTP port.

## Original Spring Initializr setup

The backend was generated with [Spring Initializr](https://start.spring.io/). The following settings are reconstructed from [pom.xml](../backend/pom.xml), the Java package and the application configuration.

| Setting | Value |
| --- | --- |
| Project | Maven |
| Language | Java |
| Spring Boot at project creation | 4.2.0 |
| Group | `tech.harishr` |
| Artifact and application name | `nexusbank` |
| Package name | `tech.harishr.nexusbank` |
| Packaging | Jar |
| Java | 25 |
| Configuration format | YAML |

Select Spring Web (MVC), Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation, Spring Boot Actuator and Spring Boot DevTools. The POM also includes Flyway's PostgreSQL module and Spring Boot test starters.

The original Initializr project has since been split. Keep `.mvn/` and the wrapper scripts in `backend/`. Put each application's sources and runtime dependencies in its own module. See [ADR 0003](03-architecture/decisions/0003-backend-structure.md) for the target service layout.
