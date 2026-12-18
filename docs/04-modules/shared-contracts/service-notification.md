# Customer service and notification interfaces

Discussion 29 · Proposed contracts for [tickets](../13-service-requests/design.md) and [notifications](../14-notifications/design.md). Use the BFF prefix `/api/v1`. Derive identity from the authenticated session. Enforce ownership, staff role, branch and assignment in the receiving service. Use idempotency keys on submissions and expected versions for competing updates.

## Ticket screens and routes

| Screen | Operations | Behavior |
|---|---|---|
| My requests and assisted intake | POST /tickets, GET /tickets | Create or list authorized requests. Accept category, subject, description and applicable resource reference. Return display number, status and deadline. |
| Ticket detail | GET /tickets/{id}, POST /tickets/{id}/messages | Return permitted timeline and unread status. Reply to a thread or supply evidence. |
| Evidence | POST /tickets/{id}/attachments, GET /tickets/{id}/attachments/{fileId} | Validate submission limits across all files and verify file, message and ticket belong together. |
| Staff workspace | POST /tickets/{id}/notes, POST /tickets/{id}/assignment | Add private notes, claim or reassign. A stale claim returns HTTP 409. |
| Queue and SLA | GET /tickets, POST /tickets/{id}/actions | Filter by queue, priority, deadline and status. Authorized staff request information, change priority, escalate or resolve. |
| Customer actions | POST /tickets/{id}/cancel, POST /tickets/{id}/accept, POST /tickets/{id}/reopen | Enforce linked operation state and applicable reopening rule. Follow [dispute contracts](../11-risk-disputes/contracts.md) for new evidence. |
| Feedback | POST /tickets/{id}/feedback | Record rating and optional comment for the resolution cycle. |

Customer Service uses the owning service's operation-specific REST interface for submission, status and cancellation under [ADR 0002](../../03-architecture/decisions/0002-service-communication.md). Persist a stable request reference before dispatch. Query after a lost response. A late result cannot override a newer confirmed version.

## Notification screens and routes

| Screen | Operations | Behavior |
|---|---|---|
| Bell and dropdown | GET /notifications/stream, GET /notifications/unread-count | Authenticate the SSE stream and scope updates to the signed-in recipient. Recover counts after reconnect. |
| Inbox | GET /notifications, PATCH /notifications/{id}, POST /notifications/read-all | Page by cursor, filter category, mark read or unread, dismiss and mark through the last visible cursor. |
| Preferences | GET or PUT /notifications/preferences | Display locked mandatory channels and reject attempts to disable them. |
| OM delivery console | GET /deliveries, GET /deliveries/{id}, POST /deliveries/{id}/retry | Filter failures, inspect sanitized attempts and request an eligible retry with reason. |
| OM announcements | POST /announcements, GET /announcements/{id} | Validate targeting and expiry, publish or schedule and show delivery history. |

Reauthorize destination links at navigation time. A notification cannot grant access to a transfer, ticket or statement. SSE carries a change hint and opaque record reference. Refresh the authorized ticket or inbox through REST. Stop streaming when the session is revoked.

## Proposed event contracts

Use AsyncAPI for Kafka and OpenAPI for REST and SSE. Include event ID, type, schema version, occurrence time, correlation ID and business reference. Use minimal routing identifiers and template parameters. Keep message bodies and attachments in Customer Service.

| Source | Event | Consumer behavior |
|---|---|---|
| Customer Service | `ticket.updated` | Refresh authorized participants using ticket ID, version and public action. Private notes must never trigger customer notices. |
| Customer Service | `ticket.escalated` | Route by queue, escalation stage and cycle. Notify the responsible manager once per stage. |
| Core Banking | `approval.requested`, `transaction.completed`, `statement.generated` | Apply category policy, mask references and link to the relevant portal record. |
| Core Banking | `dispute.updated` | Deliver the customer-safe outcome. Suppress a duplicate ordinary ticket email for the same dispute transition. |

## Acceptance checks

| Requirement | Expected result |
|---|---|
| FR-SRV-01 | Unverified contact changes preserve the original login. Reject missing identity evidence and unauthorized corrections. |
| FR-SRV-02 | Race claims and cancellation against owner execution. Only one claim wins. Preserve committed postings. Deny private note and attachment access even by direct ID. Reject six files, oversized files and mismatched signatures. |
| FR-SRV-03 | Pause for customer input across a weekend, resume with remaining time and verify one reminder and each applicable escalation. Test early acceptance, reopening before seven days, linked requests afterward and ratings outside 1–5. |
| FR-SRV-04 | Deactivation revokes sessions while branch service remains available. Reactivation reuses the original customer identity. |
| FR-NTF-01 | Disconnect during delivery, reconnect and recover missed items and counts. Dismissal preserves history. Deny another recipient's link and stream. |
| FR-NTF-02 | Disable optional email and verify mandatory alerts still arrive. Test overlapping branch and individual audiences, publication after restart and expiry before delivery. |
| FR-NTF-03 | Replay an event after consumer restart and verify one delivery record per recipient and channel. Stop SMTP, verify retries after 1, 5 and 15 minutes, then OM review. Reject OTP and expired activation retries. A completed transfer remains posted. |
