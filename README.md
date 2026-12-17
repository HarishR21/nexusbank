# NexusBank

NexusBank is a multi-branch retail banking simulation built around two Angular portals and a shared Java backend. The project explores how customer actions, employee approvals and financial records interact across a bank. All identities, funds and external payments are simulated.

**Project status** — The application skeletons, Docker Compose setup and Jenkins pipelines are in place. The [functional specification](docs/02-requirements/software-requirements-specification.md) covers 13 modules and 48 requirements. Banking workflows are planned and have yet to be implemented.

## Planned banking workflows

| Area | Responsibilities |
| --- | --- |
| Customer Portal | Apply for an account, submit simulated KYC documents, manage beneficiaries, transfer funds, download statements and raise disputes |
| Employee Portal | Verify applications, approve requests, manage branch cash, investigate fraud and review audit findings |
| Core banking | Maintain a double-entry ledger, reserve funds, settle transfers, accrue interest and reconcile balances |

For example, when a simulated external payment times out, the bank keeps the funds on hold until it confirms the outcome. A late confirmation must settle the transfer exactly once, even if the processor sends it twice. See the [transfer acceptance scenarios](docs/04-modules/06-trf.md).

## Repository and stack

| Directory | Contents |
| --- | --- |
| [backend/](backend/) | Java 25, Spring Boot 4.2, Maven, Spring Data JPA, Flyway and Actuator |
| [frontend/](frontend/) | Angular 22 workspace with Customer and Employee portals, TypeScript and SCSS |
| [infrastructure/](infrastructure/) | Docker Compose, PostgreSQL 17, Jenkins pipelines and deployment scripts |
| [docs/](docs/README.md) | Product scope, module requirements, business rules and setup guides |

The [technology baseline](docs/03-architecture/technology-baseline.md) lists planned integrations including Keycloak, Flowable, Kafka, Spring Batch and Quartz.

## Run locally

Start Docker with Compose and Linux containers. From the repository root in PowerShell, create the local configuration if it does not already exist.

```powershell
Set-Location infrastructure
if (!(Test-Path .env)) { Copy-Item .env.example .env }
```

Set `POSTGRES_PASSWORD` in `infrastructure/.env` to a nonempty local password. Keep this file out of Git. From the same PowerShell session, run

```powershell
docker compose config --quiet
docker compose up --build -d
docker compose ps
```

Open the [Customer Portal](http://127.0.0.1:4200/) and [Employee Portal](http://127.0.0.1:4201/) to view the starter applications. The [backend health endpoint](http://127.0.0.1:8080/actuator/health) should report `UP` after startup. Run `docker compose down` to stop the services and retain database data.

See the [Docker guide](docs/docker-setup.md) for troubleshooting or the [frontend](docs/frontend-setup.md) and [backend](docs/backend-setup.md) guides for development outside Docker. The [Jenkins guide](docs/jenkins.md) covers testing, publishing and branch-based deployment.

## Explore the requirements

- [Product vision](docs/01-product/product-vision.md) and [scope](docs/01-product/scope-and-exclusions.md)
- [Business rules](docs/02-requirements/business-rules.md) and [authorization matrix](docs/02-requirements/authorization-matrix.md)
- [Requirements and acceptance scenarios](docs/02-requirements/requirements-traceability.md)
