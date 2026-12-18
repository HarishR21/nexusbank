# Implementation roadmap

Use milestone-based iterations. Deliver each feature through the relevant database, API, portal, tests and documentation. Keep a working demonstration at each [release milestone](release-milestones.md). Complete the applicable [compatibility checks](technology-validation-checklist.md) before building on a dependency.

## Phase 0 Engineering foundation

Start from the [existing backend](../../backend/pom.xml), [Angular workspace](../../frontend/angular.json) and [Compose setup](../docker-setup.md). Preserve a runnable checkout between changes. The following is the initial backlog.

| Work item | Deliverable | Acceptance evidence |
|---|---|---|
| P0-01 · Establish baseline | Inventory build tools, existing Maven and Angular checks, startup commands and CI assumptions | Record versions, baseline results, Docker availability and any blocked checks before restructuring |
| P0-02 · Introduce the parent build | Move the existing backend into Core Banking and configure Maven aggregation using [ADR 0003](../03-architecture/decisions/0003-backend-structure.md) | Build Core independently and through the parent. Update affected Docker build paths and verify the existing health check. |
| P0-03 · Add service skeletons | Gateway, Customer Service, Notification Service and Payment Simulator with individual configuration and executable artifacts | Build all five independently. Verify public versus private routing and avoid executable JAR dependencies between services. |
| P0-04 · Establish persistence | Separate databases, runtime and migration roles and Flyway histories under [ADR 0009](../03-architecture/decisions/0009-migrations-and-initialization.md) | Verify clean install, repeat startup and denial of cross-service reads. Keep the gateway free of a relational database. |
| P0-05 · Establish shared conventions | Implement error responses, correlation, structured logging, health indicators and module boundary checks. Extract shared technical libraries as reuse appears. | Trace a request and a validation failure, check redaction and prove a forbidden module dependency fails a test. |
| P0-06 · Integrate local operation | Introduce [Compose profiles](../03-architecture/local-deployment.md), compatible launch helpers, example configuration and quality checks | Exercise a minimal profile and one IDE-run service. Confirm volumes survive stop/start and document the new commands. |

Preserve the existing Jenkins deployment rules. Track path and build changes with the corresponding code migration. Begin with P0-01 and refine the next work items from its results.

## Phases 1 through 14

| Phase | Main work and dependencies | Demonstrable exit |
|---|---|---|
| 1 · Portal foundation | Build [shared libraries and layouts](../03-architecture/frontend-architecture.md), themes, typed API clients, interceptors and feature stores against a small contract. | Navigate both shells, test a shared form and table and verify production budgets. |
| 2 · Identity | [Keycloak and BFF](../04-modules/01-identity-access/README.md), Redis sessions, portal guards, MFA, recovery, session controls and initial security audit. | Sign into separate realms, deny a forbidden action and revoke a session. |
| 3 · Organization and approvals | Bootstrap two OMs, [branches and staff](../04-modules/02-organization-employees/README.md), Flowable BPMN and [approval queues](../04-modules/08-approvals/README.md), timers, history and viewer. | Create a branch, appoint staff, reject self-approval and verify independent execution. |
| 4 · Messaging | [Kafka and outbox](../03-architecture/kafka-standard.md), consumer receipts, dead letters, [notifications](../04-modules/14-notifications/README.md), email, SSE and retry console. | Deliver a staff task, restart a consumer and verify one notification per channel. |
| 5 · Financial foundation | [Ledger and treasury](../04-modules/06-ledger-treasury/README.md), capital initialization, [products and accounts](../04-modules/05-accounts/README.md), holds, balances, audit and idempotency. | Balance a posting, roll back an invalid journal and race competing debits against synthetic accounts. |
| 6 · Customer onboarding | Select private storage, implement [KYC and onboarding](../04-modules/03-onboarding-kyc/README.md), first-account saga, [customer management](../04-modules/04-customer-management/README.md), nominees and dashboard. | Approve an application and recover a lost response with one customer, account and welcome notice. |
| 7 · Branch banking | [Teller sessions](../04-modules/07-teller-cash/README.md), vault, drawer funding, cash operations, approval, receipts and reconciliation. | Deposit and withdraw, resolve a count difference and close the session. |
| 8 · Internal payments | [Beneficiaries and transfers](../04-modules/09-transfers/README.md), OTP, limits, own and internal payments, approvals, schedules and history. | Authorize a transfer, verify balances and receipt and prove a repeated scheduled trigger posts once. |
| 9 · External payments | [Simulator](../04-modules/10-payment-simulator/README.md), directory, callbacks, settlement, Resilience4j and reconciliation. | Exercise all ten scenarios and recover a timeout without a duplicate debit. |
| 10 · Risk and disputes | [Flowable DMN and investigations](../04-modules/11-risk-disputes/README.md), preview, alerts, freezes, evidence, disputes and approved corrections. | Explain a held payment, clear or reject it and resolve a dispute through independent approval. |
| 11 · Financial jobs | [Spring Batch and Quartz](../04-modules/12-finance/operations.md), accruals, charges, waivers, reconciliation, recovery and job controls. | Recover missed month-end work and rerun it without duplicate postings. |
| 12 · Customer service | Complete [ticket workflows](../04-modules/13-service-requests/README.md), assignment, attachments, SLA, complaints, feedback and announcements. | Verify a paused deadline, escalation, response and resolution visible to the correct customer. |
| 13 · Reporting and audit | [Dashboards and statements](../04-modules/15-reporting/README.md), JasperReports, CSV, financial reports and [audit investigations](../04-modules/16-audit/README.md). | Reconcile a statement and trial balance, trace an approval and close a finding after reviewing evidence. |
| 14 · Portfolio release | Security, performance, browser and failure tests, monitoring, tracing, full synthetic dataset, deployment checks, diagrams, screenshots and README. | Rehearse the [demonstration](portfolio-demonstration-guide.md) and publish evidence of v1 acceptance and known limitations. |

## Dependencies that span phases

- Introduce a minimal identity fixture and direct OTP delivery for Phase 2. Bring up real staff and independent checkers in Phase 3. Access enforcement and OTP remain independent of Phase 4 messaging.
- Capture audit records and durable operation identities when each write is introduced. Add the consolidated audit workspace in Phase 13. Introduce small synthetic fixtures early and expand them for performance testing.
- Build the ticket reference and owner handoff needed by profile corrections, disputes and waivers as those flows arrive. Complete the common service workspace in Phase 12.
- Introduce PDF receipts in Phase 7 and persistent scheduling in Phase 8. Add full batch controls in Phase 11 and report exports in Phase 13.
- Include the risk decision boundary when adding debits. Exercise unfinished risk paths with controlled tests and clearly mark intermediate releases as incomplete. Verify live DMN decisions across cash, scheduled and immediate transfers in Phase 10. Preserve uncertain external holds throughout.
