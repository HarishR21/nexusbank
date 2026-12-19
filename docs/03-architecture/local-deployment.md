# Local deployment and resource plan

Discussion 33 · Accepted target for the Ryzen 5 5500U host with six cores, 8 GB RAM and approximately 200 GB reported storage. Use one environment on demand, normally development. Start production for testing and run both together only for deliberate isolation or contention checks. Demonstrations use the same deployments.

## Current and target topology

The [development Compose file](../../infrastructure/compose.yml) and [deployment Compose file](../../infrastructure/compose.prod.yml) define frontend, backend and PostgreSQL. The [current Nginx configuration](../../frontend/nginx.conf) proxies /api/ to Core Banking at `backend:8081`. Local Compose maps host port 8080 to that container port. Jenkins defaults to the full profile with all five applications. All five application images can be [built and tested separately](../docker-setup.md#build-independent-service-images). The diagram and planned profile table describe the target after gateway integration.

```mermaid
flowchart TD
    P[Portal hostnames] --> T[Cloudflare Tunnel]
    T --> N[Nginx]
    N --> U[Customer and employee Angular assets]
    N --> G[Spring Cloud Gateway / BFF]
    N --> K[Keycloak hosted identity routes]
    G --> K
    G --> R[(Redis)]
    G --> B[Core Banking]
    G --> C[Customer Service]
    G --> M[Notification Service]
    B <-->|Payment REST and callbacks| S[Payment Simulator]
    B --> Q[Kafka KRaft]
    C --> Q
    Q --> M
    Q --> C
    Q --> B
    B --> O[Private object storage]
    C --> O
    M --> E[Mailpit or SMTP]
    B --> D[(PostgreSQL)]
    C --> D
    M --> D
    S --> D
    K --> D
```

Route portal assets, API calls, authenticated SSE, browser login redirects and callbacks through the appropriate host. Allow only required browser-facing identity routes. Keep service callbacks, administrative interfaces, broker, database, Redis, storage, captured mail and management metrics private. Verify both portal origins and Keycloak redirect destinations through the tunnel. Jenkins remains owner-managed under the [existing deployment arrangement](../jenkins.md).

## Current local startup

The [PowerShell helper](../docker-setup.md#selective-startup) selects explicit container targets. PostgreSQL and provisioning are prerequisites for the four stateful applications. The Gateway currently runs independently. Local Compose keeps the existing portal and Core default and adds banking, payments, communications and full profiles. Gateway maps to 8085 on the host, leaving 8080 for Core. The [IDE override](../../infrastructure/compose.ide.yml) publishes PostgreSQL on a random loopback port for a host JVM. Jenkins uses separate projects, settings and deployment modes.

## Planned Compose profiles

| Profile | Services | Use |
|---|---|---|
| infra | PostgreSQL 17, Redis and one Kafka broker with KRaft | Shared dependencies within the active environment |
| identity | Keycloak | Hosted login and realm validation with its own PostgreSQL database |
| banking | Gateway, Core Banking and Customer Service | Session handling, customer and banking workflows |
| payments | Payment Simulator | External directory, outcomes, callbacks and reconciliation |
| communications | Notification Service and development Mailpit | Inbox, SSE and delivery. Production uses configured SMTP. |
| storage | Self-hosted S3-compatible provider | Private evidence, statements and report files |
| frontend | Nginx serving both Angular builds | Portal and BFF integration |
| monitoring | Prometheus and Grafana | Optional metrics dashboards |
| tracing | Jaeger | Optional OpenTelemetry trace collection |

Extend the local helper as the remaining dependencies become available. Support explicit service selection for narrower runs. Use Compose DNS for containers and configured host endpoints for an application running in the IDE. Avoid starting a duplicate container for that application. Wait for required dependencies to be ready before accepting work.

- For repository and migration work start PostgreSQL alone. Add Redis or Kafka for their integration tests.
- For an authenticated browser journey combine infra, identity, banking and frontend. Add communications for email verification and live updates, storage for documents and payments for external transfers. Use real dependencies for end-to-end checks.
- For a complete functional run combine the first seven profiles. Measure monitoring and tracing separately before enabling both. Stop unneeded services without deleting volumes.

## Environmental isolation

Use distinct Compose project names, networks, host bindings, persistent volumes, Spring profiles and credentials for dev and prod. Keep test fixtures disposable and separate. Use one PostgreSQL instance per deployed environment and [separate service databases and roles](decisions/0005-database-ownership.md). Isolate these resources even if selected infrastructure shares a process.

| Resource | Isolation check |
|---|---|
| Redis | Separate access scopes and environment prefixes for sessions, rate limits and caches. Development cannot resolve production sessions. |
| Kafka | Separate topic names, consumer groups, dead-letter topics and access policies under the [Kafka standard](kafka-standard.md). |
| Identity | Separate environment configuration, realm clients, callback URLs, credentials and session cookies. Keep customer and employee identities separate. |
| Object storage | Separate private buckets or equivalent isolated namespaces and credentials per environment. Restrict each service to its objects. |
| Mail | Capture synthetic development messages privately in Mailpit. Keep production SMTP credentials and recipients separate. |

Use Spring profiles for defaults and environment variables for deployment values. Commit only sanitized examples. Keep actual environment files out of Git. Scope Jenkins credentials to their deployment jobs. Keep secrets out of container images, Angular bundles, logs and validation evidence. Use separate runtime and migration credentials for each database owner.

## Initial memory estimates

These planning ranges cover one active environment. Treat them as hypotheses for the [capacity checks](technology-validation.md), not measured consumption or JVM heap settings.

| Component | Low (MiB) | High (MiB) |
|---|---:|---:|
| Gateway / BFF | 256 | 384 |
| Core Banking | 512 | 768 |
| Customer Service | 256 | 384 |
| Notification Service | 256 | 384 |
| Payment Simulator | 192 | 256 |
| PostgreSQL | 256 | 512 |
| Redis | 64 | 128 |
| Kafka | 384 | 512 |
| Keycloak | 384 | 512 |
| Object storage | 128 | 256 |
| Nginx and built portals | 32 | 64 |
| Mailpit | 32 | 64 |
| **Total** | **2752** | **4224** |

The estimated 2.69–4.13 GiB excludes Windows, Docker overhead, Jenkins, the tunnel process, browser, IDE, build tools, development servers, monitoring and tracing. Measure whole-process memory including JVM native allocations. Check actual free disk space and Docker allocation before loading test data. Size heaps, container limits and HikariCP pools from observations. Reduce the active service set before evaluating [cloud options](../01-product/future-scope.md#hosting-and-operations).

## Persistence and diagnostics

Use Flyway and [repeatable bootstrap](decisions/0009-migrations-and-initialization.md), Datafaker for explicit synthetic loads, PostgreSQL Testcontainers for integration tests and DBeaver Community as an on-demand desktop client. Inspect query plans with EXPLAIN ANALYZE and workload statistics with pg_stat_statements. Keep the total pool budget within the database connection limit.

Access private objects through a service-owned interface backed by the AWS SDK for Java. Keep ownership, versions, validation state and object references in PostgreSQL. [Provider selection](technology-validation.md#object-storage-selection) remains open.

Always collect Actuator health, Micrometer metrics, correlation IDs and structured Logback JSON with configurable rotation. Keep Prometheus, Grafana, OpenTelemetry trace export, Jaeger and k6 workloads on demand. Follow the [observability rules](../02-requirements/non-functional-requirements.md#146-logging-monitoring-and-observability) for sensitive fields and retention. A host shutdown interrupts public access. Backups and disaster recovery remain in [future scope](../01-product/future-scope.md#hosting-and-operations).
