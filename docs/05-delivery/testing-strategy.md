# Testing strategy

Follow the [quality targets and execution plan](../02-requirements/non-functional-requirements.md#test-execution-plan). Introduce tests alongside each feature. The table describes the intended suite as implementation progresses. Check the [current pipeline](../../infrastructure/ci.groovy) before claiming automated coverage.

| Frequency | Tools and scope | Evidence |
|---|---|---|
| Every build | JUnit, Mockito, AssertJ, MockMvc and ArchUnit for business rules, roles, API errors and dependencies | Named positive and negative cases, formatting, static checks and security scan results |
| Every build | Spring Boot with disposable PostgreSQL and targeted Testcontainers tests | Migration, transaction, locking, idempotency, audit and rollback evidence |
| Every build | Vitest, Angular Testing Library, HTTP testing utilities and production builds | Both portals, loading and recovery states, permission visibility, bundle budgets and coverage |
| On demand or dedicated pipeline | Kafka and Redis Testcontainers, WireMock and Awaitility | Repeated messages, delayed callbacks, cache loss, session revocation and convergence with bounded waits |
| On demand | Playwright, axe-core, keyboard checks and separate user contexts | [Browser journeys](../03-architecture/frontend-verification.md), including maker-checker and cross-customer denial |
| On demand and before the portfolio release | k6, optional metrics and traces, controlled dependency stops | [Capacity and recovery results](../03-architecture/technology-validation.md) including peak resource use |

## Local backend checks

Run the relevant command from the repository root in PowerShell after implementation is authorized. On the 8 GB host, run the heavier checks sequentially.

| Purpose | Command | Scope |
|---|---|---|
| Check shared diagnostics and the reactive gateway | `.\backend\mvnw.cmd -f backend/pom.xml -pl libraries/common-web,api-gateway -am verify` | Builds dependencies and runs the selected tests and quality checks without PostgreSQL |
| Run the Jenkins backend verification step | `.\infrastructure\verify-backend.ps1` | Uses [Docker Engine](../docker-setup.md#check-docker-access) for disposable PostgreSQL, Maven clean verify, restart, repeat provisioning, permission and migration checks |
| Check the Docker source build | `docker build --target build --build-arg SERVICE=core-banking-service --output=type=cacheonly backend` | Compiles Core and its dependencies inside Docker without starting the runtime image |
| Check service selection | `.\infrastructure\tests\localSelectionTest.ps1` | Simulates Compose calls and checks the selected targets, environment restoration on failure and volume-preserving shutdown |
| Exercise selective startup and restart | `.\infrastructure\tests\localTest.ps1` | Builds Core and both portals in a disposable Compose project, checks proxy routing and volume reuse, and starts the same Core JAR on the host. Requires Java 25 and curl.exe |
| Simulate image builds, scans and publishing | `groovy infrastructure/tests/ciTest.groovy` | Requires a compatible Groovy CLI. Uses simulated Jenkins steps |
| Simulate deployment and rollback | `.\infrastructure\tests\deployTest.ps1` | Uses simulated Docker and HTTP calls |

If the Groovy CLI is missing, the US00-05 simulation also passed with a cached Groovy 2.4.16 JAR. When that JAR is available, set `$jar` to its full path and run `java -cp $jar groovy.ui.GroovyMain infrastructure/tests/ciTest.groovy`.

Use [standalone Maven setup](../backend-setup.md#run-one-service) for individual service launches. Maven offline mode (`-o`) requires cached dependencies, including the selected Spring Boot patch. A successful install with `-DskipTests` only establishes artifact availability.

Check the current command exit status and reactor summary. Match Surefire reports in each module's `target/surefire-reports` to the run before reporting counts. A failure in an early module may leave old reports in later modules. Record the tested revision or working tree changes and any checks left to Jenkins.

## Regression scenarios

1. Submit an application, correct it, verify it as an officer and approve as a different manager. Lose the first account response and recover one account.
2. Post a teller deposit. Race two debits that cannot both be funded. Verify the original ledger, available balance, holds and audit after commit or rollback.
3. Simulate payment timeout, duplicate confirmation and delayed settlement. Check one posting per purpose. Restart consumers and verify no duplicate notifications.
4. Clear a risk hold and confirm outstanding manager approval still applies. Deny sensitive evidence to an unrelated actor.
5. Restart month-end after a committed chunk and compare statement balances, interest, charges and reconciliation with a clean run.

Record the requirement ID, test revision, environment, fixture size, actions, expected result, observed result and evidence. Run heavy suites separately on the 8 GB PC. Publish JaCoCo and Vitest coverage against [progressive targets](../02-requirements/non-functional-requirements.md#progressive-line-coverage-targets). Coverage thresholds remain advisory initially. A failed financial or authorization check requires investigation regardless of coverage.
