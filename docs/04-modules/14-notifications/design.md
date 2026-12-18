# Notification delivery and announcements

Discussion 29 · [FR-NTF-01 through FR-NTF-03](README.md) · [Interfaces and tests](../shared-contracts/service-notification.md)

## Delivery policy

Both portals have an in-app inbox. Every listed category includes in-app delivery. Only optional email can be disabled. Enforce mandatory security, financial and operational notices on the server.

| Category | Email |
|---|---|
| Account opening, deposits, withdrawals, transfers, interest credits, charges and fees | Required |
| Security alerts, password changes and beneficiary registration | Required |
| Dispute updates, statements and service deadline escalations | Required |
| Ordinary ticket updates, employee approval tasks and general announcements | Optional |

Use fixed Thymeleaf templates with masked identifiers and authenticated links. Keep passwords, codes, tokens, documents, investigation details and internal notes out of messages, history and logs. Send statements as links to authorized retrieval. Use simulated SMS only where required for verification. Keep OTP delivery separate from ordinary Kafka events and retries.

## Delivery flow

```mermaid
flowchart LR
    C[Core Banking outbox] --> K[Kafka]
    S[Customer Service outbox] --> K
    K --> N[Spring Kafka consumer]
    N --> D[(Notification PostgreSQL)]
    D --> E[Spring Mail worker]
    E --> M[Configured SMTP]
    D --> I[Spring MVC SSE]
    I --> P[Angular portals]
    Q[Quartz] --> E
```

1. Commit the originating business change and outbox event atomically. Publish with stable event identity. The transaction remains complete even if Kafka, SMTP or a browser is unavailable.
2. Resolve authorized recipients and applicable preferences. Persist the consumed event, inbox items and delivery work together before acknowledging Kafka. Uniquely identify each event, recipient and channel. Correlate onboarding and first account creation to avoid two welcome messages.
3. After commit, signal connected users through the authenticated SSE endpoint. Angular RxJS clients retrieve authorized records and unread counts. On reconnect fetch persisted changes and refresh counts. Dismissal hides the item while preserving delivery history.
4. Send ordinary email through Spring Mail and configurable SMTP. Use Mailpit for restricted synthetic mail and configure a free SMTP provider for actual demonstration delivery in the same environment. Provider selection remains open.
5. Record each attempt with timestamp, result and sanitized error. An SMTP acceptance indicates handoff. If the result is unknown after a connection loss, keep the uncertainty visible. Database deduplication cannot guarantee a single email after an ambiguous external handoff.

## Failure handling

Attempt ordinary delivery immediately. Schedule up to three additional attempts through Quartz at intervals of one, five and fifteen minutes after successive failures. Persist the next due time. On restart claim each due item once. Recheck eligibility and expiry before sending. Mark exhausted deliveries failed for Operations Manager (OM) review.

The OM can filter by channel and category, inspect attempt history and request an audited retry of an eligible failed delivery. Preserve the original event and recipient and prevent concurrent attempts. Never replay OTPs or expired activation messages. Proposed handling for ambiguous SMTP outcomes is to require OM review before resending.

## Announcements

Only an OM may publish immediately or schedule an announcement. Capture title, message, priority, audience, branch scope, publication time and expiry. Allow customers, employees or both, with specific recipients where selected. Use the fixed announcement template. Keep publication history and per-recipient delivery outcomes.

Proposed targeting evaluates current membership at publication, using customer home branch or employee assignment. Intersect all supplied filters and deduplicate recipients. After downtime publish a due announcement only if still valid. Hide expired items from active views and counts and stop pending deliveries. Retain history for authorized review.

## Proposed data model

Use `nexusbank_notification` with the notification and integration schemas from [ADR 0005](../../03-architecture/decisions/0005-database-ownership.md). Qualify recipient identifiers by identity realm.

```mermaid
erDiagram
    CONSUMED_EVENTS ||--o{ NOTIFICATIONS : generates
    ANNOUNCEMENTS o|--o{ NOTIFICATIONS : targets
    NOTIFICATIONS ||--|{ DELIVERIES : routes
    DELIVERIES ||--o{ DELIVERY_ATTEMPTS : records
```

| Table | Main fields and constraints |
|---|---|
| integration.consumed_events | Unique source event ID, type, correlation ID and processing time |
| notification.notifications | Event ID, recipient, category, safe template parameters, target reference, announcement ID, created, read and dismissed timestamps. Unique event and recipient. |
| notification.deliveries | Notification ID, channel, state, attempt count, next due time, expiry and version. Unique notification and channel. |
| notification.delivery_attempts | Delivery ID, attempt number, trigger, actor, time, outcome and sanitized failure. Unique delivery and attempt number. |
| notification.preferences | Unique recipient, category and channel, enabled flag and updated time. Only optional combinations are writable. |
| notification.announcements | Author, title, message, priority, targeting criteria, scheduled time, expiry, publication status and unique publication event ID |
