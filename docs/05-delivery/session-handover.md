# Session handover

**19 December 2026 · E00 Engineering foundation · US00-05 implemented locally**

Start with [AGENTS.md](../../AGENTS.md), the [project overview](../../README.md) and [implementation status](implementation-status.md). Check the current branch and recent commits before relying on this snapshot.

## Where work stopped

- The checkout was `feature/us00-05-api-errors` based on `development` at `2694f73` (PR #6, handover documentation). PR #5 at `ac4fc5b` remains the last confirmed implementation merge. Preserve the unrelated local `.gitignore` change if still present.
- US00-05 is Taiga story #18. Tasks #19, #20 and #21 cover API errors and correlation, logs and metrics, and automated checks respectively. The [backend guide](../backend-setup.md#diagnostics-and-build-checks) explains the shared library and separate MVC and WebFlux paths.
- The 10 passing Java tests used Spring Boot 4.2.0. Commit `9e80d90` upgraded the parent to 4.2.1. The developer chose to verify that patch in Jenkins. Confirm the tested revision, merge, deployment and Taiga status separately. A successful branch job can replace the shared development environment.
- The [Jenkins guide](../jenkins.md#choosing-a-deployment-mode) covers full and minimal modes. The gateway starts in full mode. Nginx still sends API traffic to Core Banking at `backend:8081`. Keycloak has a database reserved. Its server and login flows remain planned.
- Before a live rollout, confirm the role password setup described in the [environment guide](../jenkins.md#environment-files). The helper was tested on temporary files. Leave private settings and existing volumes alone.

## Practical notes

- During authorized testing, use the [Windows Docker checks](../docker-setup.md#check-docker-access). The host CLI reached Docker Engine 29.10.1 and Compose v5.8.1 even though the restricted shell could not find Docker. Versions may change between sessions.
- The backend has five executable services and one shared library. If VS Code reports a missing common-web artifact, follow the [Maven and IDE steps](../backend-setup.md#run-one-service). The developer confirmed the warning cleared. Keep the library out of the six-image release.
- Use the [local check guide](testing-strategy.md#local-backend-checks) for test selection. Commit each focused change as it becomes ready on the agreed branch. The developer manages branch operations and pushes by default.

## Next discussion

Check for newer US00-05 evidence first. The proposed next story is [US00-06 Run only required services](taiga-backlog.md#us00-06-run-only-required-services). Review the [local deployment design](../03-architecture/local-deployment.md) against [local Compose](../../infrastructure/compose.yml) and the [Jenkins deployment configuration](../../infrastructure/compose.prod.yml).

Plan local profiles, isolated examples and PowerShell helpers for container and IDE runs. Verify routing and volume persistence across restart with disposable resources. Account for host port 8080 being used by local Core and the standalone Gateway. Obtain actual Taiga references before committing. No US00-06 branch or task IDs were confirmed.

## Prompt for a new thread

The [conversation starter](conversation-starter.md) contains the full reusable prompt. Send this short instruction when the assistant can access the repository.

> Read and follow `docs/05-delivery/conversation-starter.md`. Recover the project context before proceeding.

Before the next handover, replace the date, checkout, latest completed work, pending verification and next discussion. Keep this prompt reusable.
