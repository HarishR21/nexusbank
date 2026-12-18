# Non-functional requirements

## 14.1 Hosting and resource constraints

Hosting and performance targets are agreed. Compare the [local resource estimates](../03-architecture/local-deployment.md) with measured results using the [validation plan](../03-architecture/technology-validation.md). Capacity measurements are pending.

| ID | Constraint | Verification |
|---|---|---|
| NFR-INF-01 | Start on one local AMD Ryzen 5 5500U PC with six cores, 8 GB host RAM and approximately 200 GB reported storage. | Check actual free space, host memory and Docker allocation before sizing containers. |
| NFR-INF-02 | Jenkins, shared development and production currently share the PC. Keep independent deployment settings and database volumes. | Verify a development deployment leaves production records and endpoint routing unchanged. |
| NFR-INF-03 | Public application hostnames use Cloudflare Tunnel. The owner manages Jenkins access separately. | Verify the intended portal routes from outside the host. |
| NFR-INF-04 | Prefer free and self-hosted services. Evaluate trials with an exit plan. Retain OCI, AWS and GCP as future hosting options. | Record ongoing cost, expiry and portability before adopting a hosted dependency. |

The [deployment guide](../jenkins.md) defines branch routing. Both environments share a failure boundary. Host shutdown, sleep or network loss interrupts public access. No separate demonstration environment is planned.

### Deployment policy

- Run one environment on demand, normally development. Within it, start only the [services needed for the task](../03-architecture/decisions/0003-backend-structure.md). Start production for testing as needed. Run both environments together only for tests that require both. Preserve each environment's data when stopping it.
- Share selected infrastructure only with separate access and data scopes. Verify that development activity cannot read or change production data. Keep databases, Redis, brokers, captured mail and administrative interfaces off public application routes.
- Evaluate cloud hosting if measured resource limits interfere with development or testing.

## 14.2 Performance and scalability

**NFR-PERF-01** — Run Grafana k6 manually with synthetic data against one active environment. Record which environment and services were running. Warm up for two minutes and measure for ten minutes per normal run. The request mix and timing below are starting test parameters.

| Scenario | Check |
|---|---|
| Normal use | Five concurrent sessions across both portals. Each performs one action every five seconds. Mix 80% reads and 20% writes. |
| Short peak | Increase to ten sessions for one minute. Check for timeouts, duplicate postings and recovery to normal latency. |
| Optional comparison | Repeat the same workload with both environments running only when testing resource contention. Report results separately. |

| ID | Measure under normal load | Target |
|---|---|---|
| NFR-PERF-02 | Local API p95 by operation class | Reads ≤ 500 ms, writes ≤ 1 second, internal transfer processing ≤ 1 second measured separately |
| NFR-PERF-03 | Initial dashboard navigation to usable content | ≤ 3 seconds |
| NFR-PERF-04 | Business commit to connected portal notification | ≤ 3 seconds |
| NFR-PERF-05 | Business commit to ordinary email handoff to SMTP | ≤ 30 seconds |
| NFR-PERF-06 | Concurrent transfers and replayed payment requests, including peak load | Zero unbalanced postings and zero duplicate financial effects |

Record public tunnel latency separately. Exclude user input, external settlement, email delivery and report generation from interactive API timings. Capture request counts, errors, host memory, paging, CPU, disk usage and container restarts. Count failed operations separately so a fast error cannot pass as a successful response.

**NFR-DATA-01** — Generate 12 months of synthetic history across 5 branches, 50 employees, 1,000 customers, 1,500 accounts, 100,000 financial transactions, 2,000 beneficiaries, 500 service requests and 100 fraud investigations. Verify record counts, ownership, balanced entries and reconciled balances before measuring.

**NFR-SCALE-01** — Use bounded database pools, indexed and paginated queries, restartable background work and idempotent consumers. Before adding backend replicas, externalize session state and verify that scheduled work runs once across replicas.

### Redis integration proposal

Start with short-lived caching of the branch directory through Spring Data Redis. Scope keys and access by environment. Invalidate affected entries after committed changes and use expiry to bound staleness. Recheck branch eligibility in PostgreSQL before acting. Keep balances, holds, posting decisions and permissions outside this cache.

Compare cold, warm and unavailable-cache runs. Measure hit rate, database reads, memory and p95 latency. With Redis unavailable, use a bounded timeout and read directly from PostgreSQL. Confirm that recovery repopulates the cache without changing a financial result. Size the cache from measurements on the 8 GB host.

## 14.3 On-demand operation and selected failure scenarios

**NFR-OPS-01** — The application may remain offline between sessions. Business operations have no time-of-day restriction while running. There is no uptime percentage, recovery deadline, automatic failover or continuous monitoring requirement. Scheduled work can only execute while the relevant services are running.

### Dependency failure exercises

Use the [failure and recovery matrix](../03-architecture/technology-validation.md#failure-and-recovery) for the full set of exercises. The examples below cover cache fallback, payment uncertainty and messaging.

| Exercise | Observable outcome |
|---|---|
| Stop Redis during a branch lookup | The portal still lists branches from PostgreSQL. Restart Redis and verify that a subsequent lookup repopulates the cache. |
| Delay a payment response, restart the application and replay confirmation | The original hold survives restart. Reconciliation settles the payment once. A duplicate callback creates no second debit or fee. |
| Stop Kafka before committing a transfer | The posting and its outbox event commit together. After Kafka returns, the consumer processes the event without duplicating the customer notification. |

Use the existing simulator and local containers for these exercises. Defer dedicated fault-injection tooling and additional resilience libraries until a concrete need arises.

## 14.4 Data consistency and concurrency

Apply these decisions to [cash and ledger operations](../04-modules/06-ledger-treasury/README.md), [payments](../04-modules/09-transfers/README.md) and [approvals](../04-modules/08-approvals/README.md). PostgreSQL owns financial state across restarts and concurrent sessions.

| ID | Decision | Required behavior |
|---|---|---|
| NFR-CON-01 | Pessimistic row locking | Lock affected accounts in stable ID order before checking available funds or changing balances and holds. Serialize changes to shared customer limits across accounts as well. |
| NFR-CON-02 | Optimistic locking | Use JPA `@Version` on mutable profiles, tickets and configuration. Reject stale changes and ask the caller to reload. Use Flowable concurrency controls for approval tasks. |
| NFR-CON-03 | Atomic posting | Use Spring `@Transactional` for internal transfers. Commit both ledger legs, balances, successful business audit and outbox record together. Roll back all of them on failure. Keep external calls outside the lock window. |
| NFR-CON-04 | Persistent idempotency | Uniquely scope each financial request key by actor and operation in PostgreSQL. Store a request fingerprint and reference to the result. Identical retries return the existing status or result. Reject conflicting payloads. |
| NFR-CON-05 | Isolation | Default to `READ COMMITTED` with explicit locks and constraints. Document and test any invariant requiring stronger isolation. |
| NFR-CON-06 | Financial integrity | Enforce unique posting references and nonnegative customer balances with database constraints. Validate equal debit and credit totals for each journal before commit. Deduplicate consumer effects by event identity. |
| NFR-CON-07 | Automated verification | Use JUnit, PostgreSQL Testcontainers and Java concurrency utilities. Coordinate independent transactions with barriers or latches and verify committed state in a fresh transaction. |

### Acceptance scenarios

| Scenario | Expected result |
|---|---|
| Submit ₹8,000 and ₹7,000 withdrawals with different keys against ₹10,000 available | Exactly one succeeds. The final balance is ₹2,000 or ₹3,000 according to the winning request. |
| Transfer in both directions between the same two funded accounts concurrently | Both complete within the test timeout, lock accounts in the same order and conserve the combined balance for fee-free transfers. |
| Submit two individually valid transfers from different accounts that together exceed one customer category limit | The combined reservations and posted usage cannot exceed that limit. |
| Send identical requests concurrently, then retry after a restart and change the amount on another retry | One operation and one posting result survive. The changed request is rejected. |
| Fail an internal transfer after writing the debit but before commit | Neither leg, balance change, success audit nor outbox event survives. |
| Save two edits against the same ticket version or complete one approval stage twice | One edit or decision wins. The other cannot overwrite it or advance a second stage. |
| Deliver a Kafka event twice | The recipient sees one notification per intended channel. |

## 14.5 Application security

These requirements extend the [identity workflows](../04-modules/01-identity-access/README.md) and [authorization matrix](authorization-matrix.md). They describe planned controls for synthetic data.

| ID | Control | Acceptance check |
|---|---|---|
| NFR-SEC-01 | Enforce Spring Security method permissions, ownership, branch scope and independent approval. Validate inputs with Jakarta Bean Validation, use parameterized queries and return sanitized errors. | Direct API calls cannot access another customer's documents, cross branch boundaries without authority or approve the caller's own request. Invalid input changes no records. |
| NFR-SEC-02 | Encrypt simulated PAN and Aadhaar with AES-GCM using standard Java APIs, a fresh unique nonce per key and encryption, and a key version. Use a separate keyed lookup value for uniqueness. Mask displayed values. | Database inspection reveals no plaintext identifiers. Repeated submission of the same normalized PAN is detected despite randomized encryption. Altered ciphertext fails authentication. |
| NFR-SEC-03 | Use Bucket4j and Redis for application rate limits. Keep Keycloak login protection separate. | Exceeding the configured quota blocks the next action. Loss of Redis cannot grant unlimited sensitive requests. Cache fallback only applies to safe reads. |
| NFR-SEC-04 | Keep tokens server-side in the BFF, use Secure and HttpOnly session cookies on HTTPS, enforce CSRF checks and explicitly allow required cross-origin access only. | A session cookie alone cannot authorize a state-changing request without a valid CSRF token. Expired or revoked sessions cannot transact. |
| NFR-SEC-05 | Externalize secrets and version encryption keys. Keycloak owns passwords. Use expiring, single-use keyed OTP hashes and private document storage. | No credentials, raw OTPs, tokens or full identity values appear in logs. Changing transaction details invalidates authorization. Consumed OTPs fail on replay. |
| NFR-SEC-06 | Automate positive and negative security tests against the backend. | Verify authorized success alongside each denied case, including file signature and size checks, and assert no unauthorized side effects. |
| NFR-SEC-07 | Keep the initial deployment self-hosted with established cryptographic libraries. | Local startup requires no hardware security module, dedicated secrets platform or enterprise security analytics service. |

### Configurable simulation limits

| Action | Limit |
|---|---|
| OTP generation | 3 per 5 minutes |
| OTP verification | 5 attempts per issued code |
| Password recovery requests | 3 per 15 minutes |
| Beneficiary registration | 5 per 10 minutes |
| Transfer initiation | 10 per minute |
| Report generation | 5 per minute |

Confirm the identity or request scope for each quota and which component enforces Keycloak-owned flows during technical design. Verify that a cache eviction cannot reset an OTP attempt count.

## 14.6 Logging, monitoring and observability

The following targets apply to the planned backend and payment simulator. Normal development runs without monitoring containers. Start the optional services only for diagnostics, learning or performance tests on the 8 GB host.

| ID | Decision | Acceptance check |
|---|---|---|
| NFR-OBS-01 | Use SLF4J and Logback for console diagnostics with bounded Docker log rotation. Keep business audits in PostgreSQL. | Rotating technical logs leaves transaction and audit history intact. |
| NFR-OBS-02 | Emit structured JSON with UTC timestamp, level, service, environment, event and message. Include trace ID, operation reference and duration where applicable. | Parse a successful request and a failure. Neither contains credentials, OTPs, tokens, raw documents or full account identifiers. |
| NFR-OBS-03 | Collect health and application metrics through Spring Boot Actuator and Micrometer even when monitoring containers are stopped. | A test request updates request counts and timings. Management metrics remain outside public portal routes. |
| NFR-OBS-04 | Use Prometheus to scrape internal metrics from the backend and simulator on demand. | With monitoring enabled, both running targets report samples. Stopping Prometheus does not block transfers. |
| NFR-OBS-05 | Use Grafana dashboards for aggregated metrics. | A test workload produces visible request latency and transaction outcomes. Metric labels exclude customer, account and transaction identifiers. |
| NFR-OBS-06 | Use OpenTelemetry and Jaeger for on-demand tracing. | Follow a simulated payment from the backend to the processor and correlate asynchronous notification work. Disabling trace export leaves business outcomes unchanged. |
| NFR-OBS-07 | Defer centralized logging with Loki. | Local troubleshooting requires only container logs and correlation identifiers. |
| NFR-OBS-08 | Separate Docker Compose profiles for monitoring (Prometheus and Grafana) and tracing (Jaeger). | Verify default startup, each profile independently and shutdown of optional services without interrupting the core application. |
| NFR-OBS-09 | Keep diagnostic retention short and configurable. | Demonstrate expiry or rotation on a test dataset. Financial and audit retention remains unchanged. |
| NFR-OBS-10 | Exclude external infrastructure alerting initially. | No external alert account is required. Banking notifications and workflow escalations still operate. |

### Dashboard coverage

Cover CPU, memory, uptime, JVM threads and garbage collection, API volume, latency and errors, database pool utilization and timeouts, transfer outcomes and pending settlements, Kafka lag and failures, Redis hit rate and memory, and batch duration, item counts and failures. Record which profiles were active during a performance run.

## 14.7 Schema migrations and synthetic data

Backup and restore work is [deferred under FS-05](../01-product/future-scope.md#hosting-and-operations). The following requirements apply to development and testing.

[ADR 0009](../03-architecture/decisions/0009-migrations-and-initialization.md) defines migration ownership, framework schemas, repeatable startup, CI checks and the three synthetic workload sizes.

| ID | Decision | Acceptance check |
|---|---|---|
| NFR-DATA-02 | Version schema changes with Flyway. Preserve applied migrations and correct them with new forward migrations. | A fresh database and an existing database upgraded from the previous schema reach the same version. Neither path generates demonstration records automatically. |
| NFR-DATA-03 | Provide a separate, manually invoked Java generator using Datafaker, with a PowerShell entry point. Accept a seed and reference date for reproducible test runs. | Two fresh installations using the same inputs reproduce the NFR-DATA-01 dataset and scenario outcomes. Verify balanced postings and include pending approvals, investigations, service requests, completed periods and explainable reconciliation discrepancies. |

## 14.8 Frontend performance, responsiveness and accessibility

These requirements apply to both Angular portals. The relationship between the two visual identities remains open. Share reusable components and design tokens while allowing each portal to define its own navigation and page layouts.

| ID | Decision | Acceptance check |
|---|---|---|
| NFR-UI-01 | Use PrimeNG components, Tailwind CSS layout utilities, SCSS and CSS variables in shared Angular libraries. | Render a shared form and table in both portals with consistent focus, validation and spacing. |
| NFR-UI-02 | Use Lucide Angular icons and Apache ECharts visualizations. | Icon-only actions have accessible names. Charts provide an equivalent text or tabular summary. |
| NFR-UI-03 | Design the Customer Portal mobile-first with full functionality across phone, tablet and desktop. | Complete a transfer, view its receipt and manage balance visibility using mobile bottom navigation and desktop sidebar navigation. |
| NFR-UI-04 | Design the Employee Portal desktop-first with full tablet support and essential mobile tasks. | Filter a paginated approval queue and inspect a request on desktop and tablet. Define and test the essential phone journeys during screen design. |
| NFR-UI-05 | Offer light, dark and system themes with persistent selection. | A selected theme survives reload. System mode follows OS changes. Check contrast and focus in both appearances. |
| NFR-UI-06 | Use standalone, zoneless-compatible components, Signals for local state, selective [NgRx Signal Store](../03-architecture/frontend-architecture.md) for shared state, RxJS for asynchronous work and Reactive Forms for input. | A Vitest component test verifies validation, loading, successful completion and a recoverable server error. |
| NFR-UI-07 | Use HttpClient, functional interceptors and route guards. Lazy-load features and charts, defer expensive views and debounce searches. | Initial navigation skips unrelated feature code. A stale search response cannot replace newer results. API authorization remains independent of routing. |
| NFR-UI-08 | Retain both portals' initial bundle warning at 500 kB and error at 1 MB. Per-component style thresholds are 4 kB and 8 kB. | Review each production build against the workspace budgets and measure usable dashboard time against NFR-PERF-03. |
| NFR-UI-09 | Target WCAG 2.2 AA practices. Formal certification is outside scope. | Check keyboard navigation, visible focus, screen reader labels, contrast, announced errors and non-colour status cues across key workflows. |
| NFR-UI-10 | Cover recent Chrome, Edge, Firefox and Safari releases, including mobile Safari. | Record browser versions and results for core workflows. Distinguish browser checks from Vitest unit and component tests. |

## 14.9 Code quality, maintainability and testing

These requirements define the intended development workflow. See the [technology baseline](../03-architecture/technology-baseline.md#engineering-and-test-tooling) for the tools and their current status.

| ID | Decision | Acceptance check |
|---|---|---|
| NFR-QA-01 | Organize Java code by feature. Use constructor injection, thin controllers, explicit transaction boundaries, external configuration and centralized API errors. Use BigDecimal for money, immutable records where appropriate, Lombok for repetitive code and MapStruct for DTO mapping. | API tests show consistent errors and no persistence entities exposed to clients. Mapping tests cover financial values and sensitive fields. |
| NFR-QA-02 | Apply Spotless formatting, Checkstyle conventions and ArchUnit dependency rules. | Verify formatting and static checks in the build. An architecture test rejects a forbidden dependency across module boundaries. |
| NFR-QA-03 | Keep Angular business logic out of templates. Use feature directories, shared components, strict TypeScript, typed forms and centralized API access. Avoid unnecessary any types. | ESLint and Prettier checks pass. Component tests cover loading, empty, error and success states. |
| NFR-QA-04 | Test business logic, persistence, API authorization, workflow decisions and financial concurrency. Exercise external calls with controlled responses and wait for asynchronous outcomes with bounded timeouts. | Include rollback, duplicate callbacks, concurrent withdrawals, declined approvals and batch restart cases. Verify committed state as well as API responses. |
| NFR-QA-05 | Test complete customer and staff journeys with Playwright in separate browser contexts. | An applicant submits, an officer verifies, a manager approves, a teller deposits and the customer transfers funds. Verify the balance and receipt without sharing sessions. |
| NFR-QA-06 | Track line coverage by area. Publish results before introducing blocking coverage gates. | Review the reports against the targets below. Critical financial and authorization scenarios remain required regardless of the percentage. |
| NFR-QA-07 | Keep main and development as integration branches. Use descriptive feature/, fix/, refactor/, test/, docs/ and infra/ branches with Conventional Commits. | Review history identifies the change type and intent, for example `test: verify concurrent withdrawals`. |

### Test execution plan

| When | Suite |
|---|---|
| Every build | Backend unit, API, architecture and core PostgreSQL integration tests, both portals' unit and component tests, coverage reports and existing security scans |
| On demand or dedicated pipeline | Kafka and Redis integration tests, including duplicate delivery and cache fallback |
| On demand | Playwright browser journeys, Grafana k6 load tests and optional SonarQube Community Build analysis |

Run heavier suites separately on the 8 GB host. The [current pipeline](../../infrastructure/ci.groovy) already runs Maven verification with a disposable PostgreSQL database and collects JaCoCo and portal test reports. Additional suites are planned.

### Progressive line coverage targets

| Area | Target |
|---|---:|
| Backend overall | 75% |
| Financial business logic | 90% |
| Authorization logic | 85% |
| Frontend business logic | 75% |
| Angular components | 65% |

These percentages are goals for future reports. Introduce blocking thresholds only after the corresponding suites are stable and their coverage scope is defined.
