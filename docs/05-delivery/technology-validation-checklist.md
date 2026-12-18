# Technology validation checklist

Use this checklist to schedule the [validation matrix](../03-architecture/technology-validation.md#incremental-checks). Check a box only after linking a tested revision and decision. The [inventory](../03-architecture/technology-validation.md#initial-inventory) records detected versions. Integration results remain pending.

- [ ] **Phase 0.** Verify Docker availability, Maven build baseline, Java and Spring compatibility, Modulith boundaries, annotation processors, Flyway, JPA, Envers and Testcontainers. Confirm dev and prod separation.
- [ ] **Phase 1.** Generate an Angular client, build the shared form and table and verify NgRx store isolation, theming, accessibility and bundle sizes.
- [ ] **Phase 2.** Select the Gateway runtime after testing Keycloak redirects, both realms, MFA, Redis sessions, CSRF, rate limits and streaming through Nginx.
- [ ] **Phase 3.** Verify Flowable BPMN schema ownership, concurrent decisions, timers and viewer integration.
- [ ] **Phase 4.** Validate KRaft, outbox, replay, dead letters, Mailpit, SMTP selection and SSE recovery.
- [ ] **Phases 5–6.** Exercise ledger invariants and saga recovery. Complete [private storage selection](../03-architecture/technology-validation.md#object-storage-selection), attachment checks and the scanning decision.
- [ ] **Phases 7–9.** Verify PDF receipts, persistent payment schedules, Resilience4j, simulator authentication and all callback scenarios. Set and record the initial settlement allocation.
- [ ] **Phases 10–11.** Validate DMN rule versioning, restricted evidence, Spring Batch checkpoints, missed-date recovery and reconciliation.
- [ ] **Phases 12–13.** Exercise SLA timers, browser notifications, dashboards, report rendering, export limits, statement retention and audit integrity.
- [ ] **Phase 14.** Repeat performance, security, host restart, monitoring and tracing checks on the release candidate. Confirm the demonstration fits the [local resource plan](../03-architecture/local-deployment.md).

Use the [evidence record](../03-architecture/technology-validation.md#evidence-record) for each run. Document a failed or unavailable dependency and its affected features. Update the technology baseline and related design when a validated choice changes.
