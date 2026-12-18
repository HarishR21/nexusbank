# Approval management

Discussion 25 · Accepted workflow for [FR-APR-01 through FR-APR-03](README.md). The Core Banking approval module embeds Flowable BPMN. The [authorization matrix](../../02-requirements/authorization-matrix.md) determines eligible roles and scope for each operation.

## Responsibility boundaries

Flowable owns progression, task claims, assignment and timers. The application owns request revisions, evidence, immutable decisions, reasoned exceptions and execution outcomes. Link requests to the deployed process version, instance and task IDs. Use Flowable APIs for engine state. Keep the user's business history readable after a process ends.

Reuse definitions for single approval, sequential decisions, conditional routing, correction and resubmission, and independent senior approval. Bind each request to its approved operation type and subject. Thresholds may vary by policy version. No dynamic process editing, user-defined roles or bulk decisions.

## Decision lifecycle

1. Persist the maker, requester, originating branch, business reference, revision, deadline and process identity. Place the next task in its role and branch queue. Candidates can inspect authorized details before claiming.
2. Require an eligible checker to claim the task before deciding. A competing claim returns a conflict and refreshes the queue. Authorized managers may reassign with a reason and a recorded handover. Recheck current scope, independence, ownership of the claim and revision at decision time.
3. Accept approval, rejection or return for correction. Require reasons for rejection, correction, override, employee cancellation and manual escalation. Preserve previous decisions. On material change, supersede the old revision and restart the required stages. A stale claim cannot authorize the revised operation.
4. For multi-stage workflows, expose PARTIALLY_APPROVED until the last required decision. Advance only once per stage, even if the caller retries. Escalation alerts the OM without extending approval authority.
5. Revalidate business state before automatic execution. For physical cash operations wait for the required teller or vault confirmation. An approved request can still fail execution. Preserve that distinction in the API, audit and dashboard.

Use the [configured deadlines](../../02-requirements/business-rules.md) with a reminder at 50%, escalation at 80% and expiry at 100%. Cash requests default to 30 minutes. A claim does not pause the deadline. Check elapsed time on decision even if the application was offline. Cancel eligible pending work before irreversible execution and release only eligible reservations. Never release an uncertain external payment on a timer.

## Execution and retry

```mermaid
flowchart TD
    A[Final approval] --> B{Physical confirmation needed?}
    B -->|Yes| C[Wait for confirmation]
    B -->|No| D[Revalidate]
    C --> D
    D -->|Invalid| E[Record failed execution]
    D -->|Valid| F[Execute with original operation reference]
    F -->|Committed| G[Record success]
    F -->|Confirmed failure| E
    F -->|Unknown| H[Look up existing result]
    H -->|Already committed| G
    H -->|Confirmed failure| E
    E -->|Authorized retry of unchanged request| D
```

Check the execution record before retrying. Keep an unknown outcome under reconciliation until confirmed. Do not repeat a physical cash handover. A changed amount, recipient or other material input requires a new approval revision. Record who requested the retry and its result. Continue to enforce the original approval authority and business invariants. An OM override is limited to permitted employee or account branch transfers with justification and independent review.

## Proposed workflow tables

```mermaid
erDiagram
    APPROVAL_REQUESTS ||--o{ APPROVAL_STAGES : requires
    APPROVAL_STAGES ||--o| APPROVAL_DECISIONS : records
    APPROVAL_REQUESTS ||--o{ APPROVAL_COMMENTS : includes
    APPROVAL_REQUESTS ||--o{ APPROVAL_ATTACHMENTS : references
    APPROVAL_REQUESTS ||--o{ APPROVAL_OVERRIDES : preserves
```

Use the application-owned `workflow` schema and [standard metadata](../../03-architecture/decisions/0006-database-conventions.md). Keep engine tables in their own schema where supported.

| Table | Principal columns and constraints |
|---|---|
| approval_requests | request_reference, revision, operation_type, operation_reference, maker_id, requester_id, branch_id, policy_version, process_definition_id, process_instance_id, approval_status, execution_status, expires_at, execution_reference and failure_code. Unique request reference and revision. |
| approval_stages | request_id, sequence_number, role, scope_branch_id, task_id, claimed_by, claimed_at and stage_status. Unique stage number within a revision. Mirror claim details for display and verify against the engine. |
| approval_decisions | Unique stage_id, checker_id, outcome, reason and decided_at. Preserve each decision without mutation. |
| approval_comments | request_id, author_id, body, visibility and created_at. Never expose internal comments to customer views. |
| approval_attachments | request_id, document_id, document_version and attached_by. Reference private evidence at the reviewed version. |
| approval_overrides | request_id, original_decision_id, actor_id, justification and recorded_at. Preserve the original evidence and decision. |

Keep assignment changes, retries and failed attempts in the business audit trail. Validate same-database task completion and business-record consistency under rollback during Flowable integration. See [interfaces and tests](../shared-contracts/teller-approval.md).
