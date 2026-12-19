# Technology validation plan

Discussion 33 · Run small proofs of concept before implementing dependent features. Keep the [technology baseline](technology-baseline.md) and [local deployment plan](local-deployment.md) aligned with the results. A version declaration or successful startup alone does not establish compatibility.

## Initial inventory

The [backend POM](../../backend/pom.xml) selects Java 25 and Spring Boot 4.2.1. The [frontend workspace](../../frontend/package.json) selects Angular 22 and TypeScript 6. During planning the local tool inventory showed Java 25.0.5.0.3, Maven 3.10.0, Node.js 24.18.0, npm 11.16.0, Angular core 22.3.3, Angular CLI 22.3.1, TypeScript 6.0.3 and Vitest 5.1.2. Docker CLI was unavailable in the planning shell. The following integration and capacity checks remain pending.

## Incremental checks

Use synthetic data. Run only the dependencies needed for each check. Record results before relying on the integration. A failed check should identify the smallest compatible alternative and the affected decision.

| Before building | Technologies | Evidence to collect |
|---|---|---|
| Service skeletons | Java, Maven, Spring Boot, Lombok and MapStruct | Clean compilation, annotation processing, generated mappings, tests and independent executable artifacts |
| Core features | Spring Modulith and ArchUnit | Allowed feature API call passes. A prohibited repository dependency fails a boundary test. |
| Persistent operations | PostgreSQL 17, Flyway, HikariCP, JPA, Envers and Testcontainers | Fresh install and upgrade, runtime grants, revision redaction, connection counts, concurrent posting and rollback under [ADR 0009](decisions/0009-migrations-and-initialization.md) |
| Authenticated portals | Gateway, BFF, Keycloak, Spring Security and Spring Session Redis | Verify compatible Spring Cloud release, gateway runtime, two realms, hosted OTP and MFA recovery, session revocation, CSRF, protected redirects and SSE reconnect through Nginx |
| Cache and request limits | Spring Data Redis and Bucket4j | Compare cold, warm and unavailable directory reads. Check invalidation, sensitive request limits and environment separation. |
| First approval | Embedded Flowable 8 BPMN and DMN | Verify framework schema ownership, transaction rollback, maker-checker separation, persistent timers after restart and weighted risk outcomes |
| Reliable events | Kafka KRaft, Spring Kafka and outbox | Interrupt broker acknowledgement, restart publisher and consumer, replay a failed event and verify one business outcome under the [Kafka standard](kafka-standard.md) |
| Notification delivery | Spring Mail, Thymeleaf, Mailpit and SMTP | Inspect masked synthetic mail, failure retries, deduplication, OTP separation and authenticated SSE recovery |
| Customer documents | AWS SDK for Java, storage provider and scanning candidate | Complete the provider checks below and verify access revocation and interrupted uploads |
| External payments | RestClient, Resilience4j, simulator and WireMock | Exercise [all ten scenarios](../04-modules/10-payment-simulator/README.md), early and repeated callbacks, timeout inquiry and one settlement posting |
| Financial processing | Quartz and Spring Batch | Restart a failed chunk and replay missed dates across month-end using [finance checks](../04-modules/12-finance/operations.md) |
| Portal development | Angular, PrimeNG, Tailwind, NgRx Signal Store and OpenAPI Generator | Compile a generated client and shared controls in both portals. Verify theme, state cleanup and production budgets under the [frontend plan](frontend-verification.md). |
| Reporting and visualization | JasperReports, JRXML, Apache Commons CSV, ECharts and bpmn-js | Render INR amounts, page breaks and running totals. Test CSV safety, chart alternatives and a lazy read-only workflow viewer. |
| Automated testing | JUnit, MockMvc, Testcontainers, WireMock, Vitest, Angular Testing Library, Playwright and axe-core | Record repeatable success and denial cases, role isolation and peak memory. Separate heavy suites on the 8 GB host. |
| Operational diagnostics | Micrometer, Prometheus, Grafana, OpenTelemetry and Jaeger | Trace a payment and asynchronous notification, inspect safe metric labels and compare memory with optional profiles off and on |

## Object storage selection

Use self-hosted S3-compatible storage as the first option. Compare candidate releases on maintenance activity, license and redistribution terms, local image availability, idle and peak memory, disk overhead, SDK compatibility and portability. Record the release and evidence used for each comparison. Confirm any cost, free allowance, trial expiry and exit path before considering a hosted alternative.

1. Use separate development and production credentials with private buckets. Verify cross-environment and unauthorized downloads fail.
2. Upload synthetic evidence, retrieve it through the authorized service, compare content and retain an earlier version after replacement. Check size, type and signature limits. Evaluate ClamAV separately under [FS-13](../01-product/future-scope.md#conditional-architecture-and-tooling-options).
3. Interrupt the upload and the subsequent metadata commit separately. Verify unavailable objects stay unadvertised and orphaned objects can be identified reliably.
4. Restart storage and confirm persistence. Exercise temporary export expiry while preserving monthly statements. Record actual footprint and choose the provider before implementing dependent workflows.

## Capacity measurement

- Record available RAM, free disk, Docker allocation, background Jenkins activity and baseline host usage. Record which applications run in the IDE. Use the [small dataset](decisions/0009-migrations-and-initialization.md) for smoke tests and the standard 12-month dataset for performance runs.
- Measure infrastructure first, then the authenticated portal, then the full functional stack. Add monitoring and tracing separately. Capture idle and peak process memory, JVM heap and native usage, host paging, CPU, disk growth, pool saturation and restarts.
- Follow [NFR-PERF-01 through 06](../02-requirements/non-functional-requirements.md#142-performance-and-scalability). Warm up for two minutes. Run five sessions for ten minutes at one action every five seconds per session with 80% reads. Test ten sessions for one minute. Record failed operations separately. Measure public tunnel latency independently.
- Check p95 reads within 500 ms, writes and internal transfers within one second, usable dashboard and connected notifications within three seconds and SMTP handoff within 30 seconds. Verify zero duplicate financial effects and zero unbalanced postings.
- Record development and production separately. Test both only when comparing contention or validating isolation. If paging or restarts interfere, reduce concurrent services, tune measured bottlenecks and repeat before considering cloud hosting.

## Failure and recovery

Use controlled stops and restarts against synthetic data. Preserve volumes. Restrict each exercise to the selected environment.

| Disruption | Expected result and recovery evidence |
|---|---|
| PostgreSQL unreachable | Reject unavailable writes. On uncertain commit, retrieve the result by reference before retry. Verify no partial journal. |
| Redis cache unavailable | An independently authorized directory read falls back to PostgreSQL with a bounded timeout. Repopulate after restart. |
| Redis session or rate-limit state unavailable | Do not grant unverified session access or unlimited sensitive requests. Verify recovery before resuming protected actions. |
| Kafka stopped | Business transaction and outbox entry persist. Resume publication and deduplicate repeated delivery. |
| Payment Simulator unreachable | Keep an uncertain hold. Reconcile by original reference and verify one debit or confirmed release. |
| SMTP unavailable | Preserve postings, retry eligible messages and surface exhausted deliveries to the OM. |
| Object storage unavailable | Keep upload or export incomplete. Prevent ready notices and broken download references. Verify recovery by stored reference. |
| Monitoring or tracing stopped | Continue banking operations with local logs and application metrics. |
| Application restarted | Resume eligible work from durable state. Verify no duplicate approvals, messages or postings. |
| Host stopped across business dates | Recover financial work chronologically, skip and notify missed unstarted transfers and reconcile previously dispatched payments. |

## Evidence record

For each run record the date, commit, tested versions, environment, profiles, dataset, reproduction steps, expected and actual outcomes, measurements, sanitized evidence location, issues, decision and follow-up. Mark unexecuted checks pending. Distinguish failed tests from unavailable prerequisites. Update the relevant architecture decision when results change the selected approach.
