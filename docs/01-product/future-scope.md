# Future scope

This register tracks work postponed during planning. The review conditions are suggestions for deciding when to revisit an item. They do not authorize implementation or set delivery dates. Keep deliberate [product exclusions](scope-and-exclusions.md) separate from this list.

## Database and persistence

| ID | Deferred item | When to revisit |
|---|---|---|
| FS-01 | Table partitioning for journal lines, transaction history, audit records and notification history | Query plans or maintenance measurements show a problem on realistic data. Compare with the indexed, unpartitioned baseline first. |
| FS-02 | Specialized indexes including GIN for JSONB, BRIN for physically ordered history and expression indexes for normalized searches | A measured query pattern warrants the storage and write cost. Standard, composite and partial B-tree indexes remain in scope. |
| FS-03 | Additional query frameworks such as QueryDSL, jOOQ or MyBatis | A concrete query remains hard to maintain with JPA Specifications, projections or Spring JdbcClient. |
| FS-04 | Separate persistence models for selected aggregates | JPA mapping constraints interfere with domain behaviour. Keep the initial combined entity model elsewhere. |

See [database integrity decisions](../03-architecture/decisions/0008-auditing-indexing-integrity.md) and [repository design](../03-architecture/decisions/0007-jpa-and-repositories.md).

## Hosting and operations

| ID | Deferred item | When to revisit |
|---|---|---|
| FS-05 | Backup and restore procedures, PowerShell scripts, recovery drills, cloud backups and disaster recovery planning | Persistent data becomes difficult to regenerate or the hosting model changes. Cover service databases, Keycloak, documents and protected key recovery together. |
| FS-06 | Cloud hosting on OCI, AWS or GCP | Measurements show the local 8 GB host cannot meet development or demonstration needs. Check cost, trial expiry and portability. |
| FS-07 | High availability, replicas, failover and Kubernetes | Continuous hosting or a dedicated scaling exercise justifies additional infrastructure. Evaluate session sharing and scheduled-job coordination first. |
| FS-08 | Eureka and Spring Cloud Config Server | Multiple hosts or a learning exercise justify replacing Compose DNS or supplementing Spring profiles and environment variables. |
| FS-09 | Centralized logging with Loki and external infrastructure alerting | Local logs and traces become insufficient or unattended operations become necessary. Banking notifications and approval escalations stay in scope. |
| FS-10 | Dedicated fault injection with Toxiproxy and broader resilience tooling | Container stop/start tests and simulator controls cannot reproduce a failure. Selective Resilience4j use at external boundaries remains in scope. |
| FS-33 | HashiCorp Vault and centralized secret rotation | Deployment scope or credential management warrants another continuously running service. |
| FS-34 | Terraform infrastructure provisioning and GitOps deployment | Repeatable multi-host provisioning or deployment drift justifies replacing the current local process. |
| FS-35 | Elasticsearch, Logstash, Kibana and external incident management | Revisit alongside FS-09 if local diagnostic logs and on-demand monitoring become insufficient. |

## Conditional architecture and tooling options

These options remain candidates. Their evaluation can end with keeping the existing approach.

| ID | Candidate | Reason to evaluate |
|---|---|---|
| FS-11 | Extract Risk or Reporting from Core Banking | Measured resource contention or independent release needs justify another service. |
| FS-12 | Debezium for change data capture | Scheduled outbox publication misses measured delivery requirements or a CDC learning exercise is planned. |
| FS-13 | ClamAV for attachment scanning | Review during document-storage design. File type, signature, size and access checks remain mandatory. |
| FS-14 | Blocking coverage thresholds | Test suites stabilize and the coverage scope for each area is clear. Keep reporting coverage meanwhile. |

Optional monitoring, tracing, load testing and static analysis remain in the [current plan](../02-requirements/non-functional-requirements.md). Running these tools on demand does not defer them.

## Identity and access

**FS-15 — Employees who also bank with NexusBank.** Revisit before allowing the same person to act as an employee and a customer. Define verified links between their separate identities, including when an existing customer joins the bank as an employee. Use those links to prevent staff from viewing or processing their own customer records, payments, approvals and disputes through employee privileges. Test both onboarding orders and preserve an audit trail.

The [current identity design](../04-modules/01-identity-access/README.md) assumes distinct people. No cross-realm matching or employee-to-customer link table is required. Independent maker-checker approval remains mandatory.

## Organization and employees

**FS-16 — Employee role changes and promotions.** Revisit when an existing employee needs to move between roles. Evaluate independent OM approval, role history, branch eligibility, replacement of affected managers, identity synchronization and session invalidation. The [current design](../04-modules/02-organization-employees/README.md) fixes the role at creation. Transfers change the assigned branch only.

## Customer management

**FS-17 — Customer 360 view.** Defer the consolidated Employee Portal dashboard and its BFF aggregation endpoint. Revisit when staff need a single view across profile, KYC, restrictions, accounts, transactions, requests, approvals and disputes. Evaluate per-section authorization, masking, access auditing and partial service failures before combining data. Current staff workflows use only the fields required for each task.

## Fraud detection and disputes

**FS-18 — Advanced fraud analysis.** Defer machine learning, behavioral analytics, device fingerprinting, geolocation detection, fraud relationship graphs and advanced anti-money laundering screening. Revisit when representative simulated data and specific investigation scenarios justify the additional processing. The [current design](../04-modules/11-risk-disputes/design.md) uses versioned weighted rules and an existing device recognition signal.

## Finance and batch processing

**FS-19 — Batch scaling.** Defer parallel steps, partitioning and distributed batch execution until measured workloads exceed the [single-worker design](../04-modules/12-finance/operations.md).

**FS-20 — Additional product terms.** Defer tiered rates, compound interest products, tax deduction on interest, minimum balance penalties and dynamic fee pricing. Keep the [initial product rules](../04-modules/12-finance/design.md) straightforward.

**FS-21 — Automated discrepancy correction.** Retain independent approval for every financial correction. Revisit automation only for well-defined discrepancy classes with auditable safeguards.

## Customer service and notifications

**FS-22 — Customer support expansion.** Defer live chat, typing indicators, online presence, an AI chatbot, a knowledge base and advanced assignment algorithms. Start with [threaded tickets and queue routing](../04-modules/13-service-requests/design.md).

**FS-23 — Additional communication channels.** Defer real SMS gateways, WhatsApp, mobile push and browser push. Keep simulated mobile verification separate from [ordinary notifications](../04-modules/14-notifications/design.md).

**FS-24 — Communication management.** Defer dynamic template editing, marketing campaigns and multilingual notifications. Operations Managers can publish targeted announcements using the existing templates.

## Reporting and audit

**FS-25 — Reporting expansion.** Defer a custom report builder, interactive BI platform, separate reporting warehouse, predictive analytics, Excel exports and regulatory reporting integrations. Start with the [predefined catalogue](../04-modules/15-reporting/design.md).

**FS-26 — Statement protection.** Defer digitally signed and password-protected PDFs. Keep monthly statements private and recheck authorization on download.

**FS-27 — Audit enhancements.** Defer cryptographic hash chains, external immutable storage and automated anomaly detection. Retain the [append-only audit controls](../04-modules/16-audit/README.md).

## Service contracts and messaging

**FS-28 — Event infrastructure.** Defer Schema Registry, Avro or Protobuf, Kafka Connect, Debezium outbox capture and multiple brokers. Revisit when schema coordination, publishing throughput or availability requirements exceed the [local Kafka design](../03-architecture/kafka-standard.md).

**FS-29 — Additional contracts.** Defer Pact consumer-driven tests, gRPC and GraphQL. Reassess if independently released clients or measured communication needs justify expanding the [REST standard](../03-architecture/rest-api-standard.md).

## Angular portals

**FS-30 — Workspace and state management.** Defer micro-frontends, Nx migration and a full NgRx Store with actions, reducers and effects. Revisit if independent delivery or state complexity outgrows the [Angular CLI workspace and feature stores](../03-architecture/frontend-architecture.md).

**FS-31 — Additional client platforms.** Defer a progressive web application, offline banking and native mobile apps. Both portals target responsive browsers with online banking operations.

**FS-32 — Frontend tooling and experience.** Defer Storybook, internationalization and advanced frontend analytics. Reassess as the shared component catalogue, supported languages or usage measurement needs expand.
