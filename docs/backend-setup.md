# NexusBank backend setup

The [parent POM](../backend/pom.xml) builds five executable Spring Boot applications. Run the shared Maven Wrapper from `backend/`. Each main class lives under `tech.harishr.nexusbank` in the package shown below.

| Maven module | Entry point under the base package | Standalone port | Runtime |
|---|---|---:|---|
| api-gateway | gateway.ApiGatewayApplication | 8080 | WebFlux |
| core-banking-service | core.CoreBankingApplication | 8081 | MVC with PostgreSQL |
| customer-service | customer.CustomerServiceApplication | 8082 | MVC |
| notification-service | notification.NotificationServiceApplication | 8083 | MVC |
| payment-simulator | simulator.PaymentSimulatorApplication | 8084 | MVC |

All five expose Actuator health and info. The gateway skeleton runs a reactive web server. Spring Cloud Gateway routing, BFF sessions and downstream integrations remain planned. The existing Compose stack still directs requests to Core Banking at `backend:8080`. Stop that stack or override `SERVER_PORT` before running the gateway locally on the same port.

### Run a standalone service

For example, from the repository root in PowerShell, run Customer Service without a database.

```powershell
Set-Location backend
.\mvnw.cmd -pl customer-service spring-boot:run "-Dspring-boot.run.profiles=dev"
```

From another terminal run `Invoke-RestMethod http://localhost:8082/actuator/health`. Substitute the module and port above for another service. Select dev, test or prod using `SPRING_PROFILES_ACTIVE` for packaged applications. The test profile requests an ephemeral port. Core Banking needs the database settings below.

## Run an existing checkout

Install JDK 25 and PostgreSQL. Set `JAVA_HOME` to the JDK directory and make sure `psql` is on your PATH. The included Maven Wrapper downloads Maven 3.10.3 on first use.

Core Banking's [application.yaml](../backend/core-banking-service/src/main/resources/application.yaml) enables Flyway migrations and Hibernate schema validation. These steps use a local PostgreSQL server on port 5432. The [Docker setup](docker-setup.md) runs a separate PostgreSQL instance accessible only inside Compose.

### Create the database once

Connect as a PostgreSQL administrator.

```powershell
psql -h localhost -p 5432 -U postgres -d postgres
```

At the psql prompt, create the application role, set its password when prompted and create the database.

```sql
CREATE ROLE nexusbank LOGIN;
\password nexusbank
CREATE DATABASE nexusbank OWNER nexusbank;
\q
```

### Configure and start the application

From the repository root, run these commands in PowerShell. Enter the role password you just set. Repeat the environment settings in each new terminal session.

```powershell
cd backend
$env:SPRING_DATASOURCE_URL = 'jdbc:postgresql://localhost:5432/nexusbank'
$env:SPRING_DATASOURCE_USERNAME = 'nexusbank'
$env:SPRING_DATASOURCE_PASSWORD = (Get-Credential -UserName nexusbank -Message 'PostgreSQL password').GetNetworkCredential().Password
.\mvnw.cmd -pl core-banking-service spring-boot:run
```

Open the [Core Banking health endpoint](http://localhost:8081/actuator/health) and check for `"status":"UP"`.

### Test and package

Stop the server with Ctrl+C. In the same terminal, run the tests and build the executable JAR. The application context test needs access to PostgreSQL.

```powershell
.\mvnw.cmd clean verify
```

This builds the whole reactor. To verify only Core Banking using its own POM and the local parent, run `.\mvnw.cmd -f core-banking-service/pom.xml clean verify` instead. To include any required reactor dependencies in a selected build, use `.\mvnw.cmd -pl core-banking-service -am clean verify`.

Each application produces its own JAR, for example `backend/core-banking-service/target/core-banking-service-0.0.1-SNAPSHOT.jar`. Under each module's `target/` directory, open `site/jacoco/index.html` for coverage and `surefire-reports/` for JUnit XML.

To check all modules independently after reactor verification, run this loop from `backend/` with the same database settings.

```powershell
foreach ($module in ([xml](Get-Content pom.xml -Raw)).project.modules.module) {
    .\mvnw.cmd -B -f "$module/pom.xml" -DskipTests package
    if ($LASTEXITCODE) { throw "Packaging failed for $module" }
}
```

[Jenkins](jenkins.md) runs the same verification with the `test` profile and a temporary PostgreSQL 17 container. It supplies `DB_URL`, `DB_USERNAME` and `DB_PASSWORD` for that build. No test environment file is needed.

## Original Spring Initializr setup

The backend was generated with [Spring Initializr](https://start.spring.io/). The following settings are reconstructed from [pom.xml](../backend/pom.xml), the Java package and the application configuration.

| Setting | Value |
| --- | --- |
| Project | Maven |
| Language | Java |
| Spring Boot | 4.2.0 |
| Group | `tech.harishr` |
| Artifact and application name | `nexusbank` |
| Package name | `tech.harishr.nexusbank` |
| Packaging | Jar |
| Java | 25 |
| Configuration format | YAML |

Select Spring Web (MVC), Spring Data JPA, PostgreSQL Driver, Flyway Migration, Validation, Spring Boot Actuator and Spring Boot DevTools. The POM also includes Flyway's PostgreSQL module and Spring Boot test starters.

The original Initializr project has since been split. Keep `.mvn/` and the wrapper scripts in `backend/`. Put each application's sources and runtime dependencies in its own module. See [ADR 0003](03-architecture/decisions/0003-backend-structure.md) for the target service layout.
