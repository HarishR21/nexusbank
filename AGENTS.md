# Working on NexusBank

NexusBank is a portfolio banking simulation. The developer is learning Java, Spring Boot, Angular, microservices and delivery automation. Explain the reasoning behind each important change and point to code the developer can study.

## Starting a thread

Use the [full conversation starter](docs/05-delivery/conversation-starter.md) for a comprehensive project review in a new conversation.

1. Read the [project overview](README.md), [latest handover](docs/05-delivery/session-handover.md) and [implementation status](docs/05-delivery/implementation-status.md).
2. Check `git status -sb`, `git log --oneline --decorate -15` and the relevant diff. Compare the current checkout with the last recorded merge. Preserve unrelated edits. Do not assume a feature branch is merged or that a merge was deployed.
3. Use the [documentation index](docs/README.md) to locate the requirements, business rules, module design, architecture decisions and tests for the current [story](docs/05-delivery/taiga-backlog.md). Inspect the corresponding code and configuration. Report discrepancies and their implications.
4. For a context recovery request, stay read-only. Summarize verified progress, open questions and the proposed next story. Wait for direction before editing, building or starting services. An explicit request to implement work authorizes proceeding within its scope.

## How to collaborate

- Work one story at a time. Explain its purpose, dependencies, affected files, expected behavior and verification plan. Surface decisions that change scope or an agreed design before implementing them.
- For hands-on setup, explain the commands, their effects and expected results first. Let the developer try them unless asked to perform the setup. The developer manages Jenkins administration, external credentials, Taiga and branch operations by default.
- For approved coding work, implement and test it. Explain important changes with concrete examples from the repository. Identify checks that failed, were skipped or still need an external environment.
- Use synthetic data. Inspect example configuration only. Never print secrets or commit private environment files. Use disposable resources for tests and clean up only what the test created. Obtain explicit authorization before destructive operations, changing credentials, pushing, merging, rebasing or deploying externally. A push can replace the shared development deployment.

## Engineering decisions

- Follow the [architecture decisions](docs/03-architecture/decisions/0003-backend-structure.md) and existing package-by-feature conventions. Keep dependencies in the modules that need them. Respect [service database ownership](docs/03-architecture/decisions/0005-database-ownership.md) and [Flyway history](docs/03-architecture/decisions/0009-migrations-and-initialization.md).
- Distinguish requirements and planned tools from running functionality. Consult [future scope](docs/01-product/future-scope.md) before expanding a story. Document agreed deferrals there.
- Use Windows PowerShell and the Windows Docker CLI with Docker Engine, Linux containers and Compose. If a restricted shell cannot find Docker, follow the [host checks](docs/docker-setup.md#check-docker-access) before proposing installation or WSL changes. The shared Ryzen 5500U host has 8 GB RAM and roughly 200 GB storage. Prefer free or self-hosted tools, bounded parallelism and one active environment. Development and production share the host. There is no separate demo environment.
- Select checks from the [testing strategy](docs/05-delivery/testing-strategy.md) and [definition of done](docs/05-delivery/definition-of-done.md). See the [backend](docs/backend-setup.md), [frontend](docs/frontend-setup.md), [Docker](docs/docker-setup.md) and [Jenkins](docs/jenkins.md) guides for commands.

## Git and continuity

- Follow the [development workflow](docs/05-delivery/development-workflow.md). When asked to create a branch, start from the agreed development revision and use a name such as `feature/us00-05-api-errors`.
- On the agreed feature branch, commit progressively as each focused change is ready. Run relevant checks and review the diff before moving to the next change. Avoid saving the whole story for one final commit. For Taiga work, use the actual numeric task or story reference as the Conventional Commit scope, for example `feat(16): separate Flyway and runtime access`. Ask for missing references before committing. Never infer them from backlog numbering. Explain the reason, changes and verification in the body. Review staged paths and run `git diff --cached --check`.
- Update affected guides and the [implementation status](docs/05-delivery/implementation-status.md) after each story. Record the revision, environment, evidence and pending work. Check current command output before citing test reports. Earlier reports can survive a failed or interrupted build. Update merge information once verified.
- Refresh the [handover](docs/05-delivery/session-handover.md) before switching threads, typically after five to eight stories. Replace stale next steps. Keep historical evidence in the status document and commitments in the backlog.
