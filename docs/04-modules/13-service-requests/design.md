# Customer service tickets

Discussion 29 · [FR-SRV-01 through FR-SRV-04](README.md) · [Interfaces and verification](../shared-contracts/service-notification.md)

Customer Service owns routing, correspondence, deadlines and feedback. Core Banking decides and executes banking operations. Share references and authorized outcomes under [ADR 0005](../../03-architecture/decisions/0005-database-ownership.md). Use a unique display number such as `SR-2026-000001` alongside the internal UUID. A ticket number confers no access.

## Intake and ownership

Offer direct edits for photograph, preferences, occupation and income. Follow [customer verification](../04-customer-management/contracts.md) for email and simulated mobile changes. Require evidence and officer review for address changes and Branch Manager (BM) approval for identity and KYC corrections. A support reply cannot substitute for verification or approval.

| Category | Initial queue |
|---|---|
| Personal information, address, KYC and digital access | Home branch Banking Officer (BO) |
| Account service, fee waiver and account closure | Servicing branch BO |
| Transaction dispute | [Dispute team by category](../11-risk-disputes/design.md) |
| Suspected fraud | Central Risk Analyst |
| Complaints and feedback | Responsible BM |
| General enquiries | Responsible BO |

For general requests use the customer's home branch. When an account is the subject use its servicing branch. Eligible staff can claim unassigned tickets. Managers may assign or reassign within their scope. Record queue, assignee, actor, time and reason for each change. A concurrent claim has one winner.

Verified digital activation, deactivation and reactivation use the [existing identity](../01-identity-access/README.md). Deactivation revokes sessions and preserves branch services. Reactivation reconnects the existing customer subject to eligibility. Neither action changes account status.

## Lifecycle

```mermaid
stateDiagram-v2
    [*] --> Submitted
    Submitted --> Assigned
    Assigned --> InProgress
    InProgress --> WaitingForCustomer
    WaitingForCustomer --> InProgress
    InProgress --> PendingApproval
    PendingApproval --> InProgress
    InProgress --> Resolved
    Resolved --> Closed
    Resolved --> Reopened
    Closed --> Reopened
    Reopened --> InProgress
    Submitted --> Cancelled
    Assigned --> Cancelled
    InProgress --> Cancelled
```

- Require a public resolution summary and a confirmed outcome for linked work. An approval alone cannot prove execution. Close on acceptance or seven days after resolution. During that interval permit reopening even after early acceptance. Afterward require a new ticket referencing the original.
- For disputes, retain the [new-evidence workflow](../11-risk-disputes/contracts.md). Ask Core to reopen the original dispute and preserve the original ticket link. Ordinary ticket expiry cannot erase the investigation or create duplicate active disputes.
- Cancellation applies to pending reversible work, including customer and approval waits. For linked operations, request cancellation from the owner and mark cancelled only on confirmation. On timeout keep the ticket pending and query by reference. If execution already won the race, record the result and offer the appropriate correction or dispute route.
- Collect an optional one-to-five-star rating and comment after resolution. Managers see aggregate satisfaction within their reporting scope.

## Deadlines

Use [continuous elapsed time](../../02-requirements/business-rules.md#work-queues-and-timing) including weekends. Critical suspected fraud gets four hours, high transaction discrepancies 24 hours, medium account or profile changes three days and low general enquiries five days. Category sets initial priority. Require reasons for priority changes and manual escalations.

Pause only while awaiting customer information. Resume on reply with prior elapsed time intact. Approval waits and reassignment do not stop the clock. Remind at 75%, record the breach and escalate branch tickets to the BM at expiry, then to the Operations Manager (OM) after another 24 active hours. Overdue central risk cases go straight to the OM. Preserve prior breaches on reopening.

Proposed implementation uses persisted deadline checkpoints and unique reminder and escalation keys per resolution cycle. Recalculate overdue work after restart. For a medium ticket paused after 24 hours, 48 active hours remain regardless of the length of the pause.

## Conversation and documents

Show a threaded timeline with authors, timestamps, status changes, unread indicators and resolution. Keep employee-only notes, internal assignments and their attachments out of customer responses, counts, events and downloads. Use [notification signals](../14-notifications/design.md) to refresh the authorized thread.

Allow up to five PDF, JPG, JPEG or PNG files per submission, each up to 5 MB. Check size, content type and signature before accepting. Store versions in private object storage with metadata in Customer Service. Recheck ticket access and message visibility for every download. Record sensitive access. Provider selection remains open for infrastructure validation.

## Proposed data model

Use the `service` schema in `nexusbank_customer`. Keep external actor and operation identifiers as references.

```mermaid
erDiagram
    TICKETS ||--o{ TICKET_HISTORY : records
    TICKETS ||--o{ TICKET_MESSAGES : contains
    TICKET_MESSAGES ||--o{ ATTACHMENTS : includes
    TICKETS ||--o{ TICKET_READS : tracks
    TICKETS ||--o{ TICKET_CYCLES : measures
    TICKETS ||--o{ OPERATION_LINKS : delegates
    TICKETS ||--o{ FEEDBACK : receives
```

| Table | Main fields and constraints |
|---|---|
| tickets | Unique display number, customer, account, category, queue, branch, assignee, priority, state, original ticket, version |
| ticket_history | Ticket, actor, action, prior and new values, reason, visibility, UTC time and correlation ID. Append only. |
| ticket_messages | Ticket, parent message within thread, sender, visibility, text, time and unique client request key |
| attachments | Message, private object key, version, validated type, size, digest and uploader |
| ticket_reads | Unique ticket and viewer pair, last visible message read |
| ticket_cycles | Ticket and cycle number, start, active elapsed time, pause start, deadline, reminder, escalation, breach, resolution and closure times |
| operation_links | Ticket, owner, operation reference, state and last confirmed version. Unique owner and operation pair. |
| feedback | Ticket, resolution cycle, rating from 1 to 5, optional comment and submission time |
