# NexusBank documentation

Start with the [product vision](01-product/product-vision.md) and [scope](01-product/scope-and-exclusions.md). The **functional baseline v1** describes agreed behavior for a portfolio banking simulation. The repository currently contains application scaffolding and deployment infrastructure.

| Reader task | Document |
|---|---|
| Understand the people and terminology | [Actors](01-product/actors-and-responsibilities.md) · [Glossary](01-product/glossary.md) |
| Find business outcomes | [Business requirements](01-product/business-requirements.md) |
| Explore the 13 requirement groups and end-to-end flows | [Software requirements specification](02-requirements/software-requirements-specification.md) |
| Find requirements, design and interfaces by module | [Module index](04-modules/README.md) |
| Check defaults and exceptions | [Business rules](02-requirements/business-rules.md) |
| Determine who can act or approve | [Authorization matrix](02-requirements/authorization-matrix.md) |
| Review hosting, performance, concurrency, security, observability and frontend targets | [Non-functional requirements](02-requirements/non-functional-requirements.md) |
| Check development standards, test suites and coverage goals | [Quality requirements](02-requirements/non-functional-requirements.md#149-code-quality-maintainability-and-testing) · [Engineering tools](03-architecture/technology-baseline.md#engineering-and-test-tooling) |
| Locate acceptance scenarios | [Traceability matrix](02-requirements/requirements-traceability.md) |
| Distinguish installed and selected technologies | [Technology baseline](03-architecture/technology-baseline.md) |
| Plan local infrastructure and verify capacity | [Deployment and resource estimates](03-architecture/local-deployment.md) · [Technology validation and failure checks](03-architecture/technology-validation.md) |
| Understand the five planned backend applications | [ADR 0001 — Service boundaries](03-architecture/decisions/0001-service-boundaries.md) |
| Trace REST calls, Kafka events and onboarding recovery | [ADR 0002 — Inter-service communication](03-architecture/decisions/0002-service-communication.md) |
| Design and test service contracts | [REST API standard](03-architecture/rest-api-standard.md) · [Kafka standard](03-architecture/kafka-standard.md) · [Event envelope schema](03-architecture/contracts/event-envelope.v1.schema.json) |
| Plan Angular features and user journeys | [Frontend architecture](03-architecture/frontend-architecture.md) · [Portal navigation and UI](03-architecture/portal-design.md) · [Verification plan](03-architecture/frontend-verification.md) |
| Locate planned Maven modules, Java packages and local development guidance | [ADR 0003 — Backend structure](03-architecture/decisions/0003-backend-structure.md) |
| Decide where business rules, transactions and events belong | [ADR 0004 — Selective domain-driven design](03-architecture/decisions/0004-domain-modelling.md) |
| Find database owners, domain schemas and cross-service references | [ADR 0005 — Database ownership](03-architecture/decisions/0005-database-ownership.md) |
| Choose identifiers, SQL names, monetary precision and time types | [ADR 0006 — Database conventions](03-architecture/decisions/0006-database-conventions.md) |
| Map entities, select fetch plans and paginate queries | [ADR 0007 — JPA and repositories](03-architecture/decisions/0007-jpa-and-repositories.md) |
| Review audit history, immutable records, indexes and constraints | [ADR 0008 — Database integrity](03-architecture/decisions/0008-auditing-indexing-integrity.md) |
| Plan schema upgrades, first startup and synthetic data generation | [ADR 0009 — Migrations and initialization](03-architecture/decisions/0009-migrations-and-initialization.md) |
| Find deferred work and reasons to reconsider it | [Future scope](01-product/future-scope.md) |
| Start implementation and plan releases | [Delivery index](05-delivery/README.md) · [Phase 0 backlog](05-delivery/implementation-roadmap.md#phase-0-engineering-foundation) · [Release milestones](05-delivery/release-milestones.md) |
| Enter work in Taiga | [Epics, user stories and tasks](05-delivery/taiga-backlog.md) |

## Running the existing project

[Backend](backend-setup.md) · [Frontend](frontend-setup.md) · [Docker](docker-setup.md) · [Jenkins](jenkins.md)

## Decision history and maintenance

The original discussion is kept locally in `docs/Product & Planning/Business-and-func-req.md`. This baseline incorporates the subsequent 13 approvals. Later agreements take precedence, including one operating policy across deployments, two active Operations Managers, optional customer TOTP and a generic external simulator.

Update the module, shared rules, permissions and traceability together when behavior changes. Keep IDs stable. Record architectural trade-offs separately as decisions are validated. Follow the [implementation roadmap](05-delivery/implementation-roadmap.md) and run the technology checks incrementally before building dependent features. Track postponed decisions in the [future-scope register](01-product/future-scope.md).
