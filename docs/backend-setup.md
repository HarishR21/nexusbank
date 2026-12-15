# NexusBank backend setup

The Spring Boot application lives in `backend/`. Its entry point is `tech.harishr.nexusbank.NexusbankApplication`.

## Run an existing checkout

Install JDK 25 and PostgreSQL. Set `JAVA_HOME` to the JDK directory and make sure `psql` is on your PATH. The included Maven Wrapper downloads Maven 3.10.3 on first use.

The shared [application.yaml](../backend/src/main/resources/application.yaml) enables Flyway migrations and Hibernate schema validation. These steps use a local PostgreSQL server on port 5432. The [Docker setup](docker-setup.md) runs a separate PostgreSQL instance accessible only inside Compose.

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
.\mvnw.cmd spring-boot:run
```

Open the [Actuator health endpoint](http://localhost:8080/actuator/health) and check for `"status":"UP"`.

### Test and package

Stop the server with Ctrl+C. In the same terminal, run the tests and build the executable JAR. The application context test needs access to PostgreSQL.

```powershell
.\mvnw.cmd clean verify
```

The resulting artifact is `backend/target/nexusbank-0.0.1-SNAPSHOT.jar`.

Open `backend/target/site/jacoco/index.html` to see which code the tests exercised. Maven writes JUnit XML to `backend/target/surefire-reports/`.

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

To recreate the project in an empty directory, generate and extract the ZIP so that `pom.xml`, the Maven Wrapper files and `src/` sit directly under `backend/`. Keep the hidden `.mvn/` directory with the wrapper scripts.
