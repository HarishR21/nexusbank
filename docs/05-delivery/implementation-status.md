# Implementation status

For a new thread, use the [conversation starter](conversation-starter.md) with the [working agreement](../../AGENTS.md) and [latest handover](session-handover.md).

Last reviewed on 19 December 2026 on `feature/us00-06-selective-startup` based on `feature/us00-05-api-errors` at `aed1840`. The current epic is **E00 Engineering foundation**. The next planned story is [US01-01](taiga-backlog.md#us01-01-build-the-portal-shells).

This record tracks repository evidence. Taiga holds board states and assignments. The [backlog](taiga-backlog.md) defines 15 epics, 85 stories and 255 tasks. The [roadmap](implementation-roadmap.md) defines the intended sequence.

## E00 Engineering foundation

| Story | Taiga references | Evidence | Remaining work |
| --- | --- | --- | --- |
| US00-01 Establish the build baseline | Unconfirmed | Developer reported working Java 25, Maven, Node 24, npm, Docker, Compose and Git, successful local startup and passing backend and frontend pipeline tests. | No separate story merge identified. |
| US00-02 Introduce the Maven parent | Story #6 | PR #3 merged as `ea15744`. The [parent POM](../../backend/pom.xml) and Core Banking module were introduced in `9c5a21e`. | Parent build exercised again in US00-04. |
| US00-03 Create service skeletons | Story #10, tasks #11–13 | PR #4 merged as `1f9f4ad`. Five Spring applications, independent images, health checks and six-image Jenkins publishing logic. | Live publication of the latest revision is unverified. |
| US00-04 Isolate service databases | Story #14, tasks #15–17 | PR #5 merged as `ac4fc5b`. Database roles, four Flyway histories, Keycloak database ownership and Jenkins deployment modes. | Live pipeline and deployment results for the merge are unconfirmed. |
| US00-05 Standardize API errors and diagnostics | Story #18, tasks #19–21 | Implemented locally. Shared Problem Details, correlation, structured JSON logs, private request metrics and Maven quality checks. See [diagnostics](../backend-setup.md#diagnostics-and-build-checks). | Review, merge, live Jenkins verification and Taiga closure unconfirmed. |
| US00-06 Run only required services | Story #22, tasks #23–25 | [Local profiles and host debugging](../docker-setup.md#selective-startup) implemented on the feature branch. Existing default startup and Jenkins deployment settings are preserved. | Merge, live pipeline and Taiga closure unconfirmed. |

E01–E14 remain planned in this snapshot. Existing portal and backend scaffolding does not establish completion of their business workflows.

## Verification recorded during implementation

- **US00-03** — The packaged JAR hashes matched Maven output. All five Java images started individually. A local Trivy check reused eight common layers when scanning a second service. The [Groovy tests](../../infrastructure/tests/ciTest.groovy) exercise pipeline helpers using simulated Jenkins steps.
- **US00-04** — [Backend verification](../../infrastructure/verify-backend.ps1) passed six Java tests, including a denied Core-to-Customer connection. After restarting disposable PostgreSQL and repeating provisioning, SQL checks covered 45 role/database combinations and four migration histories.
- **Deployment** — An isolated Docker project ran all six application images plus PostgreSQL. Both portal and service health checks passed. A simulated portal outage triggered recovery to minimal mode. [Deployment tests](../../infrastructure/tests/deployTest.ps1) also cover the previous Core port and repository. The Docker exercise used local images and a repackaged frontend with the updated Nginx configuration. It skipped registry pulls. Production Compose configuration was validated without deploying production.
- **US00-05** — Local verification on Spring Boot 4.2.0 of the changes through `2a80037` passed 10 Java tests, Spotless, Checkstyle, ArchUnit and PostgreSQL restart and permission checks. The tests cover MVC and WebFlux errors, outbound correlation, safe request logs, request timings and private metrics. All five services compiled offline from their own POMs after the parent and common-web were installed locally.
- **Delivery checks for US00-05** — Local, minimal and full Compose configurations, simulated pipeline and deployment tests and the Core Docker source build stage passed. No live publication or deployment was attempted. VS Code may require [importing the new library](../backend-setup.md#run-one-service).
- **US00-05 follow-up** — Spring Boot Binder confirmed the development logger keys in all five profiles for `b9b8b76`. The subsequent parent update to 4.2.1 in `9e80d90` awaits Jenkins evidence from the developer. The earlier test counts apply to 4.2.0.

- **US00-06** — Verified default and optional Compose models, simulated profile selection, and exercised both portal routes against Core on Spring Boot 4.2.1. A synthetic row survived container recreation and switching to host Core with disposable PostgreSQL. Host Core reached UP using the IDE callback with UTC. Default IDE debugger attachment and running every optional application together remain unverified.

## Maintaining this record

After each story, update its row with the actual Taiga references, implementation state, merge evidence, checks performed and outstanding issues. Add an epic section when work begins there. Keep local tests, Jenkins results, deployment evidence and Taiga closure distinct. Record the tested revision and environment when available. Refresh the [handover](session-handover.md) when the next thread needs a new starting point.
