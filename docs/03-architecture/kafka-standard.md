# Kafka event and delivery standard

Discussion 31 · Accepted design for the [service communication model](decisions/0002-service-communication.md). Use Spring for Apache Kafka for committed business facts. Keep immediate decisions, payment callbacks and status inquiries on [REST](rest-api-standard.md). Deliver OTPs independently.

## Topics and ownership

Use logical names `nexusbank.<domain>.v1`. Isolate development and production topics, dead-letter topics and consumer groups through environment configuration. On a shared broker prefix names with the environment, for example `dev.nexusbank.transaction.v1`. Give each independent subscription its own stable group. Authorize publishers by service and restrict readers to domains they need.

| Logical topic | Event examples | Producer and purpose |
|---|---|---|
| nexusbank.customer.v1 | customer.created, customer.profile.updated, customer.digital-access.changed, onboarding.application.submitted, customer.onboarding.completed | Customer Service updates projections and prompts notices |
| nexusbank.account.v1 | account.created, account.status.changed, account.restriction.changed | Core Banking announces account changes |
| nexusbank.transaction.v1 | transaction.completed, transaction.failed, transaction.reversed, transfer.skipped | Core Banking reports confirmed outcomes |
| nexusbank.approval.v1 | approval.requested, approval.decided, approval.expired, onboarding.approval.decided | Core Banking routes tasks and informs Customer Service of onboarding decisions |
| nexusbank.risk.v1 | fraud.alert.created | Core Banking routes restricted alerts |
| nexusbank.dispute.v1 | dispute.updated | Core Banking publishes customer-safe changes |
| nexusbank.service.v1 | ticket.updated, ticket.escalated | Customer Service signals timeline and deadline changes |
| nexusbank.finance.v1 | charge.outstanding, finance.job.completed, finance.job.failed, cash.discrepancy.detected, treasury.movement.executed | Core Banking routes operational updates |
| nexusbank.reporting.v1 | statement.generated, report.ready | Core Banking signals authorized retrieval |
| nexusbank.audit.v1 | audit.finding.assigned, audit.finding.overdue | Core Banking routes remediation tasks |

**Proposed additional mappings.** Use `nexusbank.organization.v1` for Core branch and employee changes, and `nexusbank.identity.v1` for identity owner events such as `identity.credential.changed`. Retain the [identity](../04-modules/01-identity-access/contracts.md), [organization](../04-modules/02-organization-employees/contracts.md) and [onboarding](../04-modules/03-onboarding-kyc/contracts.md) event names. Include teller session events in finance. Keep confidential evidence out of notifications.

## Contract and ordering

Use the [JSON Schema envelope](contracts/event-envelope.v1.schema.json) and [transaction example](contracts/transaction-completed.v1.example.json). Validate with format checks enabled. The envelope checks shared fields. Each event type needs its own payload schema and AsyncAPI binding during implementation.

- Generate a stable UUID v7 eventId once. Preserve eventType, schemaVersion, UTC occurredAt, source, correlationId, aggregateType, aggregateId and data across publication retries. Use opaque references and decimal strings for amounts.
- Key records by aggregateId when ordering matters. Preserve order per aggregate in the publisher. For projections carry a source revision in data, discard stale revisions and reconcile gaps with the owner. Do not assume ordering across topics or after replay.
- Store schemas in the repository. Describe channels, keys, producers, consumer groups, payloads and examples in AsyncAPI. Within v1 add optional fields only. Readers tolerate unknown optional fields. Introduce a new topic major and schema version for breaking changes. Keep the same business identity across migrations.
- Allowlist payload fields. Exclude credentials, tokens, OTPs, unnecessary personal details and private notes from events, logs and failure metadata. Validate the schema before publication and again before consumption.

## Local defaults

| Setting | Initial value |
|---|---|
| Brokers, partitions per topic and replication factor | One each |
| Delivery | At least once |
| Publisher poll | Every second |
| Ordinary topic retention | Seven days |
| Dead-letter retention | Fourteen days |
| Published outbox cleanup | Seven days after confirmed publication |
| Consumer retry delays | One, five and fifteen seconds after successive transient failures |

Single-broker operation has no replica failover. Topic retention bounds replay even when the application runs intermittently. Use the [local failure checks](../02-requirements/non-functional-requirements.md) before relying on the defaults.

## Publication and processing

1. Commit the business change and outbox row in the same local transaction. Store event ID, key, topic, envelope, creation time, attempt state and publication time. Never delete unpublished events based on age.
2. Publish pending records and mark published only after broker acknowledgement. A crash between acknowledgement and marking may publish the same event again. Retry the original ID. Keep network calls outside financial locks.
3. In one local consumer transaction, claim a unique subscription and event ID, apply the change and persist any follow-up delivery work. Commit the Kafka offset only after local commit. A duplicate with a committed receipt needs no further effect. Never mark failed work processed.
4. Preserve deduplication evidence through the full replay window including dead-letter and manual recovery. Keep permanent business uniqueness constraints for financial effects. The 24-hour REST key cleanup does not govern consumer receipts.
5. For external delivery, persist work before attempting it. Apply [notification delivery retries](../04-modules/14-notifications/design.md) separately. Kafka retries must not resend a completed email or reverse a posting.

## Failure and replay

Retry transient handler failures three times. Route malformed or unsupported events directly to quarantine. After exhaustion publish to a restricted dead-letter topic for the failed subscription. Include original coordinates, event ID when readable, group, attempts, failure time and sanitized error. Isolate original bytes from the operator view. Acknowledge the source offset only after confirmed quarantine. If quarantine is unavailable, retain the original offset and prevent later commits from skipping it.

An Operations Manager can inspect sanitized failure details and request an audited replay after the cause is resolved. Validate the event, record the reason and target only the failed subscription. Preserve original event identity and deduplication checks. Do not edit financial facts or replay invalid payloads. Record the outcome and retain unresolved references for investigation.

**Proposed offline recovery.** On restart compare stored offsets with available history. If a prior subscription has lost its position or events have expired, flag the gap instead of silently jumping to the newest offset. Reconcile affected projections and outstanding work against authoritative service records. When the original event cannot be reconstructed, record an unresolved exception for review. Keep originals in the owning service under its retention policy. Kafka is a bounded delivery channel.

## Verification

Use Kafka and PostgreSQL Testcontainers with Spring Boot Test and Awaitility. Exercise the following cases on demand under the [test plan](../02-requirements/non-functional-requirements.md).

- Stop Kafka during a posting and recover once the broker returns. Interrupt publication after acknowledgement and consumption after local commit. Expect one durable effect per subscriber.
- Test valid and malformed envelopes, optional fields, incompatible versions, stale revisions, missing offsets and environment isolation.
- Exhaust retries, interrupt dead-letter publication and verify no lost offset. Replay twice into one group and verify unaffected groups receive no additional work.
- Confirm old unpublished records survive cleanup and financial operations remain unique after the replay window. Verify notification failures never restart financial processing.
