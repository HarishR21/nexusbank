# NexusBank

NexusBank is a multi-branch retail banking simulation built around two Angular portals and a shared Java backend. The project explores how customer actions, employee approvals and financial records interact across a bank. All identities, funds and external payments are simulated.

**Project status** — The navigable portal previews, backend skeletons, Docker Compose setup and Jenkins pipelines are in place. The [functional specification](docs/02-requirements/software-requirements-specification.md) covers 13 requirement groups and 48 requirements. The [non-functional requirements](docs/02-requirements/non-functional-requirements.md) define performance, security, accessibility and testing goals. The 16 module designs are documented. The authenticated employee dashboard supports branch administration, staffing, transfers and [independent approval reviews](docs/04-modules/08-approvals/README.md#employee-review-inbox). Customer banking transactions remain planned.

## Implementation plan

The portal foundation includes a [Pay preview](docs/frontend-setup.md#pay-preview). The [identity and access phase](docs/05-delivery/taiga-backlog.md#e02-identity-and-access) starts with an [isolated customer sign-in flow](backend/keycloak/README.md) using Keycloak, Redis and Mailpit. The [local launcher](docs/docker-setup.md#authenticated-local-portals) starts both authenticated portals by default. Bare Compose and the explicit minimal profile retain the previews. The [delivery plan](docs/05-delivery/README.md) connects 15 phases to [ten proposed releases](docs/05-delivery/release-milestones.md), from the initial build through the v1.0.0 portfolio demonstration. See the [module index](docs/04-modules/README.md) for requirements, contracts and tests by functional area.

## Planned banking workflows

| Area | Responsibilities |
| --- | --- |
| Customer Portal | Apply for an account, submit simulated KYC documents, manage beneficiaries, transfer funds, download statements and raise disputes |
| Employee Portal | Verify applications, approve requests, manage branch cash, investigate fraud and review audit findings |
| Core banking | Maintain a double-entry ledger, reserve funds, settle transfers, accrue interest and reconcile balances |

For example, when a simulated external payment times out, the bank keeps the funds on hold until it confirms the outcome. A late success posts the customer debit once, even if the processor sends it twice. A separate settlement confirmation clears the payable. See the [transfer acceptance scenarios](docs/04-modules/09-transfers/README.md).

## Repository and stack

| Directory | Contents |
| --- | --- |
| [backend/](backend/) | Five Spring Boot 4.2 applications in one Java 25 Maven reactor, WebFlux for the Gateway and MVC for the other services |
| [frontend/](frontend/) | Angular 22 workspace with Customer and Employee portals, TypeScript, SCSS, PrimeNG, Tailwind CSS and Lucide. Both portals use [sample OpenAPI client configuration](docs/frontend-setup.md#sample-portal-client) and include an appearance selector and a synthetic branch search. |
| [infrastructure/](infrastructure/) | Docker Compose, PostgreSQL 17, Jenkins pipelines and deployment scripts |
| [docs/](docs/README.md) | Product scope, module requirements, business rules and setup guides |

## Planned technology stack

Each [service skeleton](docs/backend-setup.md) builds independently as a JAR and [Docker image](docs/docker-setup.md#build-independent-service-images). Local Compose runs Core Banking by default. The [local startup helper](docs/docker-setup.md#selective-startup) can select individual containers or run a Java service on the host for debugging. Jenkins deploys all five Java applications by default. In the [target architecture](docs/03-architecture/decisions/0001-service-boundaries.md), the Gateway will serve both portals, Customer Service will own onboarding, Core Banking will handle financial operations, risk and reporting, Notification Service will deliver updates, and the Payment Simulator will model external transfers. See the [communication flows](docs/03-architecture/decisions/0002-service-communication.md) and [Maven structure](docs/03-architecture/decisions/0003-backend-structure.md).

The [domain design](docs/03-architecture/decisions/0004-domain-modelling.md) follows an internal transfer from balance checks through a balanced ledger posting. It shows which changes must commit together and how the notification service learns about the transfer afterward.

| Area | Selected tools |
| --- | --- |
| [Portal UI](docs/03-architecture/frontend-architecture.md) | Apache ECharts, Angular Signals, selective NgRx Signal Store, RxJS, Reactive Forms and OpenAPI-generated clients |
| Identity and access | Keycloak, Spring Security OAuth2 Client, server-side sessions and Bucket4j with Redis |
| Banking workflows | Flowable BPMN for approvals, DMN for risk decisions, Spring Batch and Quartz for recurring work |
| Events and communication | Apache Kafka with a transactional outbox, Redis caching, Spring Mail, Thymeleaf and Server-Sent Events |
| Reports and evidence | JasperReports, Apache Commons CSV, S3-compatible storage and Hibernate Envers |
| Diagnostics | Structured Logback logs and Micrometer metrics, with optional Prometheus, Grafana, OpenTelemetry and Jaeger |

The [technology baseline](docs/03-architecture/technology-baseline.md) distinguishes installed and planned integrations. The [local deployment design](docs/03-architecture/local-deployment.md) targets one active environment on an 8 GB PC with optional monitoring and tracing. The [validation plan](docs/03-architecture/technology-validation.md) tracks compatibility, recovery and capacity checks.

## Testing and code quality

The [Jenkins pipeline](infrastructure/ci.groovy) runs Maven verification against a disposable PostgreSQL cluster and tests both Angular portals. It collects JaCoCo and Vitest coverage reports, builds and scans five service images and one shared frontend image, then publishes them to Docker Hub. Both Jenkins jobs default to [full deployment](docs/jenkins.md#choosing-a-deployment-mode). Choose `DEPLOY_MODE=minimal` for Core Banking, the frontend and PostgreSQL only.

The [backend diagnostics guide](docs/backend-setup.md#diagnostics-and-build-checks) covers shared API errors, request correlation, structured logs, Micrometer and the Spotless, Checkstyle and ArchUnit checks.

Planned additions include Lombok and MapStruct for Java development and Testcontainers, WireMock and Awaitility for integration tests. The frontend plan pairs ESLint and Prettier with Angular Testing Library and Playwright. Resource-intensive k6 and SonarQube analyses will run on demand.

See the [test execution plan and coverage targets](docs/02-requirements/non-functional-requirements.md#test-execution-plan) and [tooling status](docs/03-architecture/technology-baseline.md#engineering-and-test-tooling). Coverage targets are advisory during initial development.

## Run locally

Start Docker with Compose and Linux containers. From the repository root in PowerShell, create the local configuration if it does not already exist.

```powershell
Set-Location infrastructure
if (!(Test-Path .env)) { Copy-Item .env.example .env }
```

Set `POSTGRES_PASSWORD` for a new server. Preserve the administrator settings on existing volumes. The helper below generates missing service passwords without replacing populated entries. One PostgreSQL instance hosts [five service databases](docs/backend-setup.md#database-ownership). Keep this file out of Git. From the same PowerShell session, run

```powershell
.\set-service-passwords.ps1 -Path .env
docker compose config --quiet
docker compose up --build -d
docker compose ps
```

For all local services, run `.\local.ps1 -Profile full -Build` from `infrastructure/` after preparing the local secrets above. This includes Keycloak, Redis and Mailpit. The full helper selects [authenticated portals and local user setup](docs/docker-setup.md#authenticated-local-portals). Minimal startup retains the previews. See [selective startup](docs/docker-setup.md#selective-startup) for ports and smaller selections.

For a smaller session, start from a stopped local stack and run `.\local.ps1 -Profile payments` from `infrastructure/` to start only the simulator and its database prerequisites. Use `.\local.ps1 -Down` to keep its volume when finished.

For the default stack, open the [Customer Portal](http://127.0.0.1:4200/) and [Employee Portal](http://127.0.0.1:4201/) to open the respective Keycloak login pages. The [backend health endpoint](http://127.0.0.1:8080/actuator/health) should report `UP` after startup. Run `docker compose down` to stop the services and retain database data.

See the [Docker guide](docs/docker-setup.md) for troubleshooting or the [frontend](docs/frontend-setup.md) and [backend](docs/backend-setup.md) guides for development outside Docker. The [Jenkins guide](docs/jenkins.md) covers testing, publishing and branch-based deployment.

## Explore the requirements

- [All 16 module designs](docs/04-modules/README.md), including [reports and statements](docs/04-modules/15-reporting/design.md) and [audit management](docs/04-modules/16-audit/README.md)
- [REST API standard](docs/03-architecture/rest-api-standard.md) and [Kafka event contracts](docs/03-architecture/kafka-standard.md)
- [Customer and employee portal navigation](docs/03-architecture/portal-design.md) and [frontend verification plan](docs/03-architecture/frontend-verification.md)

- [Product vision](docs/01-product/product-vision.md) and [scope](docs/01-product/scope-and-exclusions.md)
- [Future scope and review conditions](docs/01-product/future-scope.md)
- [Database ownership](docs/03-architecture/decisions/0005-database-ownership.md), [integrity checks](docs/03-architecture/decisions/0008-auditing-indexing-integrity.md) and [migration plan](docs/03-architecture/decisions/0009-migrations-and-initialization.md)
- [Business rules](docs/02-requirements/business-rules.md) and [authorization matrix](docs/02-requirements/authorization-matrix.md)
- [Requirements and acceptance scenarios](docs/02-requirements/requirements-traceability.md)

### Local branch administration

On the E03 feature branch, the authenticated Employee Portal includes retail branch setup, manager appointments, lifecycle history, a closure checklist and [employee transfers](docs/04-modules/02-organization-employees/contracts.md#us03-04-employee-transfers). See [local manager setup](docs/docker-setup.md#optional-branch-manager) and [integration boundaries](docs/04-modules/02-organization-employees/contracts.md#us03-02-implementation). Runtime verification is pending.
