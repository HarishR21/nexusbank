# Implementation status

For a new thread, use the [conversation starter](conversation-starter.md) with the [working agreement](../../AGENTS.md) and [latest handover](session-handover.md).

23 December 2026 on feature/us03-01-bootstrap-administration from fc68392. Local development contains E01 through 37de286. E02 and E03 merge and deployment status remain unconfirmed.

## E03 Organization and approvals

US03-01 #69 implemented locally on Windows PowerShell. Task #70 (08a5a30) adds two atomic founding appointments with identity reconciliation. Task #71 (e3b08ad) connects staff permissions and both authenticated portals through the full local helper. Task #72 (a3acb18) adds [synthetic setup and replay coverage](../docker-setup.md#authenticated-local-portals). Source and staged diff review only. The developer deferred builds and tests until at least two stories have been implemented. Replay, concurrent startup, activation, browser isolation and the remaining E02 acceptance criteria stay open. No live setup, push, deployment or Taiga closure confirmed.

US03-02 #73 implemented on the same local branch. #74 added directory records and appointments (a7191b0) and an optional local BM (ee32912). #75 added scoped directory reads and lifecycle actions (c7e3394) with Spring Data Redis (b97296b). #76 added closure decisions and responsibility checks (44be269). The employee dashboard is ac535a6. See [implemented contracts and integration boundaries](../04-modules/02-organization-employees/contracts.md#us03-02-implementation) and [local BM setup](../docker-setup.md#optional-branch-manager). Windows PowerShell source and staged diff review only. No builds, migrations, service startup, tests or deployment. Verify V008 through V010, concurrent appointments, rollback and session revocation, scoped cache invalidation, each closure blocker and both browser roles in the deferred batch. Financial and customer obligation producers remain pending. Next planned story is US03-03 Appoint and manage staff.

This record tracks repository evidence. Taiga holds board states and assignments. The [backlog](taiga-backlog.md) defines 15 epics, 85 stories and 255 tasks. The [roadmap](implementation-roadmap.md) defines the intended sequence.

## E00 Engineering foundation

| Story | Taiga references | Evidence | Remaining work |
| --- | --- | --- | --- |
| US00-01 Establish the build baseline | Unconfirmed | Developer reported working Java 25, Maven, Node 24, npm, Docker, Compose and Git, successful local startup and passing backend and frontend pipeline tests. | No separate story merge identified. |
| US00-02 Introduce the Maven parent | Story #6 | PR #3 merged as `ea15744`. The [parent POM](../../backend/pom.xml) and Core Banking module were introduced in `9c5a21e`. | Parent build exercised again in US00-04. |
| US00-03 Create service skeletons | Story #10, tasks #11–13 | PR #4 merged as `1f9f4ad`. Five Spring applications, independent images, health checks and six-image Jenkins publishing logic. | Live publication of the latest revision is unverified. |
| US00-04 Isolate service databases | Story #14, tasks #15–17 | PR #5 merged as `ac4fc5b`. Database roles, four Flyway histories, Keycloak database ownership and Jenkins deployment modes. | Live pipeline and deployment results for the merge are unconfirmed. |
| US00-05 Standardize API errors and diagnostics | Story #18, tasks #19–21 | PR #7 merged as 41d8aef. Shared Problem Details, correlation, structured JSON logs, private request metrics and Maven quality checks. See [diagnostics](../backend-setup.md#diagnostics-and-build-checks). | See E00 update below. |
| US00-06 Run only required services | Story #22, tasks #23–25 | [Local profiles and host debugging](../docker-setup.md#selective-startup) merged in PR #8 at 8cf5ad6. Existing default startup and Jenkins deployment settings are preserved. | See E00 update below. |

The developer confirmed the E00 Jenkins development pipeline passed. The job revision, current live deployment and Taiga closure were not independently verified. The developer manages removal of the early v0.1.0 tag.

## E01 Portal foundation

US01-01 (story #27) is implemented locally. Task #28 added lazy routes in f7b4e27, #29 added navigation in 9ce3159 and #30 added focus tests in bdec898. Both portals share the same approach but own separate route lists and preview components. FR-SCP-01 portal separation is visible. AC-SCP-01 access enforcement awaits identity and backend implementation.

Windows local verification on Node 24.18 passed four Angular tests. Production builds at 9ce3159 emitted lazy chunks and initial bundles of 229.50 kB customer and 229.09 kB employee. Headless Chrome on local production output confirmed navigation, main focus, employee menu collapse and no horizontal overflow at 360, 500, 752 and 1264 CSS pixels. Manual keyboard traversal, screen readers, other browsers, Jenkins, deployment, merge and Taiga closure remain pending.

US01-02 (story #31) is implemented locally. Task #32 added workspace libraries in 214804f, #33 integrated themed controls in 8217795 and #34 added the sample directory and tests in 95aa699. Windows local checks passed six Angular tests and both production builds (421.65 kB customer and 421.47 kB employee initial bundles). The deferred 644.93 kB directory loads on both landing pages. Chrome at 360 and 1264 CSS pixels confirmed dark appearance, preference storage and two Park results without horizontal page overflow. OS theme changes, full accessibility checks, Docker, Jenkins, merge and Taiga closure remain unverified.

US01-03 (story #35) is implemented locally. Task #36 generated the sample client in c50c0f4, #37 added HTTP providers in aa8cc0c and #38 verified cursor paging and transfer replay protection in 3608587. On Windows, client regeneration produced no diff. Both Angular suites passed nine tests each using mock HTTP. Initial production bundles were 447.63 kB customer and 447.45 kB employee. Live BFF and CSRF integration, Docker, Jenkins, deployment, merge and Taiga closure remain unverified.

US01-04 (story #39) introduced a typed Pay preview with NgRx Signals 22.0.1 in e8b5a2d (#40), cancellable RxJS search and session cleanup in c828982 (#41) and recovery tests in c360deb (#42). On Windows, 12 customer and 9 employee tests passed. Both production builds passed with initial bundles of 457.33 kB customer and 447.66 kB employee. The preview uses a synthetic fixture and an in-memory session-end event. Authenticated logout awaits E02. Browser, Docker, Jenkins, merge and Taiga results for this branch remain unverified.

## E02 Identity and access

US02-01 #44 implemented locally. Task #45 added the realm and provider in 238dc0d and relocated them in d559a58. Task #46 added the BFF, identity mapping and UI in df854d8. Task #47 fixed template rendering and verified both sign-ins in b17e520. Windows local verification passed 10 Java tests, database restart checks, 17 customer tests and the 458.34 kB customer production build. The [isolated HTTP test](../../backend/keycloak/README.md) passed password and email code login, wrong code rejection, applicant 403, customer 200, suspension, CSRF and logout using PostgreSQL, Redis, Keycloak and Mailpit. See the [handover](session-handover.md) for remaining browser, security and delivery checks.

US02-02 #48 on Windows. #49 (36888e7) adds hosted enrollment and preference changes. #50 (91912cb) adds recovery and a [local operator approval](../../backend/keycloak/README.md). #51 extends the disposable HTTP scenario with invalid verification, ten codes and replay after interrupted enrollment. No build, startup or tests run by developer request until E02 ends. Verify native forms, replacement and regeneration, branch expiry and isolation, and existing realm settings then. Staff service requests and mandatory notifications remain pending.

US02-03 #52 on Windows. #53 (0868bec) adds employee realm, invitation command and Core mappings. #54 (127dd5d) adds TOTP, session checks, Gateway, Angular staff access and independent recovery approval. #55 adds expiry, approval policy and simulated provider tests. No build, service startup or tests run at developer request. See [employee setup and limitations](../../backend/keycloak/README.md#employee-activation). Integration, operator provisioning, durable recovery from provider failures and notifications remain open.

US02-04 #56 on Windows. #57 (5af2765) adds common-security, service-owned session records, history, revocation and Gateway token refresh. #58 (c7fee31) adds permission checks, guarded security settings, deadline warnings and tab messaging. #59 adds disposable HTTP and Angular coverage. No tests, builds or services run at developer request. [Session boundaries](../../backend/keycloak/README.md#portal-sessions) include successful portal admissions only, application-level revocation and pending Keycloak logout. Verify both portals and migrations at E02 completion.

US02-05 #60 on Windows. #61 (f68fe1e) adds login and recovery budgets and temporary lockout. #62 (6a705bd) adds hosted reset with MFA, security mail, provider session removal and live provider checks. #63 adds sanitized provider audit and recent denials in both portals. See [limits and pending checks](../../backend/keycloak/README.md#login-protection-and-recovery). No builds, service startup or tests run. A maintained password blocklist, durable notification delivery and existing realm rollout remain open.

US02-06 #64 on Windows. #65 (945669b) binds authorization to a locked instruction revision. #66 (a82377d) adds the protected API, customer screen, Redis verifier and email delivery. #67 adds PostgreSQL tests and an isolated HTTP scenario for edited instructions and competing submissions. See [payment setup](../../backend/keycloak/README.md#payment-verification). Future workflows must create instructions and consume authorization during execution.

E02 compile pass after #66 with the #67 scenarios present. Offline Maven compiled the Keycloak provider and test-compiled Gateway, Customer Service, Core Banking and their reactor dependencies. Angular ngc --noEmit passed for both applications. Node syntax check passed for identityTest.mjs. No tests, services, containers or Jenkins jobs were run. Runtime behavior remains unverified.

Jenkins follow-up on feature/us02-06-payment-verification after cfd19c5. Both Gateway Surefire reports showed Spring attempting to instantiate abstract SharedSecurity. Commit 73fae85 scopes concrete portal beans to the appropriate profiles. Added required braces in staff code and normalized local Windows Java line endings. Offline Maven verify passed across the reactor with tests restricted to ApiGatewayApplicationTests, GatewayDiagnosticsTests, StaffAccessTests and StaffRecoveryTests (six passed). Database tests, portal profiles, Docker and the Jenkins rerun remain unverified.

Customer portal follow-up after 7c935f6. Updated access fixtures for permitted actions, denied malformed permissions and rendered the deferred directory explicitly in its test. The local Jenkins-equivalent customer coverage command reported 21 tests, zero failures and zero errors. The developer reported the employee suite passed. Jenkins rerun of the customer fix is pending.

## Verification recorded during implementation

Trivy follow-up after fd2e5cb on the US02-06 branch. Jenkins exceeded the filesystem scan deadline after the database download succeeded. The [pipeline](../../infrastructure/ci.groovy) now stages Maven metadata, excludes generated targets and allows two workers and 30 minutes. The local Windows archive check found 1,527 POMs and the Groovy pipeline helper tests passed. No live scanner or Jenkins rerun yet.

**US02-01 local startup follow-up, 23 December 2026.** On feature/us02-01-customer-auth after 4fdb712, local full and identity profiles include Keycloak, Redis and Mailpit. Compose service selection was checked with synthetic values and PowerShell syntax was checked statically. The developer will run the build and startup checks. Portal routing and Jenkins deployment are unchanged. The earlier isolated sign-in test used a separately packaged provider.

- **US00-03** — The packaged JAR hashes matched Maven output. All five Java images started individually. A local Trivy check reused eight common layers when scanning a second service. The [Groovy tests](../../infrastructure/tests/ciTest.groovy) exercise pipeline helpers using simulated Jenkins steps.
- **US00-04** — [Backend verification](../../infrastructure/verify-backend.ps1) passed six Java tests, including a denied Core-to-Customer connection. After restarting disposable PostgreSQL and repeating provisioning, SQL checks covered 45 role/database combinations and four migration histories.
- **Deployment** — An isolated Docker project ran all six application images plus PostgreSQL. Both portal and service health checks passed. A simulated portal outage triggered recovery to minimal mode. [Deployment tests](../../infrastructure/tests/deployTest.ps1) also cover the previous Core port and repository. The Docker exercise used local images and a repackaged frontend with the updated Nginx configuration. It skipped registry pulls. Production Compose configuration was validated without deploying production.
- **US00-05** — Local verification on Spring Boot 4.2.0 of the changes through `2a80037` passed 10 Java tests, Spotless, Checkstyle, ArchUnit and PostgreSQL restart and permission checks. The tests cover MVC and WebFlux errors, outbound correlation, safe request logs, request timings and private metrics. All five services compiled offline from their own POMs after the parent and common-web were installed locally.
- **Delivery checks for US00-05** — Local, minimal and full Compose configurations, simulated pipeline and deployment tests and the Core Docker source build stage passed. No live publication or deployment was attempted. VS Code may require [importing the new library](../backend-setup.md#run-one-service).
- **US00-05 follow-up** — Spring Boot Binder confirmed the development logger keys in all five profiles for `b9b8b76`. The subsequent parent update to 4.2.1 in `9e80d90` awaits Jenkins evidence from the developer. The earlier test counts apply to 4.2.0.

- **US00-06** — Verified default and optional Compose models, simulated profile selection, and exercised both portal routes against Core on Spring Boot 4.2.1. A synthetic row survived container recreation and switching to host Core with disposable PostgreSQL. Host Core reached UP using the IDE callback with UTC. Default IDE debugger attachment and running every optional application together remain unverified.

## Maintaining this record

After each story, update its row with the actual Taiga references, implementation state, merge evidence, checks performed and outstanding issues. Add an epic section when work begins there. Keep local tests, Jenkins results, deployment evidence and Taiga closure distinct. Record the tested revision and environment when available. Refresh the [handover](session-handover.md) when the next thread needs a new starting point.
