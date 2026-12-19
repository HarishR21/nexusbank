# Session handover

**19 December 2026 · E00 Engineering foundation · Next up US00-05**

Start with [AGENTS.md](../../AGENTS.md), the [project overview](../../README.md) and [implementation status](implementation-status.md). Check the current branch and recent commits before relying on this snapshot.

## Where work stopped

- The checkout was `development`, aligned with the local `origin/development` reference at `ac4fc5b`. PR #5 merged US00-04, including deployment mode changes. The last feature commit was `2e13d74`. There was an unrelated local edit to `.gitignore`. Preserve it if still present.
- Local verification passed. No live Jenkins result or Taiga closure for the merge was confirmed. Check the actual revision before reporting what is deployed. Several branch jobs share the same development environment.
- The [Jenkins guide](../jenkins.md#choosing-a-deployment-mode) covers full and minimal modes. The gateway starts in full mode. Nginx still sends API traffic to Core Banking at `backend:8081`. Keycloak has a database reserved. Its server and login flows remain planned.
- Before a live rollout, confirm the role password setup described in the [environment guide](../jenkins.md#environment-files). The helper was tested on temporary files. Leave private settings and existing volumes alone.

## Next discussion

Read [US00-05 Standardize API errors and diagnostics](taiga-backlog.md#us00-05-standardize-api-errors-and-diagnostics), the [REST failure contract](../03-architecture/rest-api-standard.md#failures), [non-functional requirements](../02-requirements/non-functional-requirements.md) and [backend structure](../03-architecture/decisions/0003-backend-structure.md).

1. Inspect the current error handlers, logging configuration, Actuator exposure and build checks. Compare the reactive gateway with the four Spring MVC applications.
2. Propose how to return RFC 9457 Problem Details, propagate correlation IDs and redact sensitive data across both web stacks. Explain which tests will demonstrate consistent errors and safe logs.
3. Cover the remaining story tasks for health metrics, formatting and architecture checks. Confirm scope with the developer and obtain actual Taiga references for the story and its three tasks before committing.

No US00-05 branch or task IDs were confirmed at handover. US00-06 follows and covers local selective startup. Reassess both against the latest checkout.

## Prompt for a new thread

The [conversation starter](conversation-starter.md) contains the full reusable prompt. Send this short instruction when the assistant can access the repository.

> Read and follow `docs/05-delivery/conversation-starter.md`. Recover the project context before proceeding.

Before the next handover, replace the date, checkout, latest completed work, pending verification and next discussion. Keep this prompt reusable.
