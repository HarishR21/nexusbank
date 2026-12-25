# Approval management

[Module index](../README.md) | Core Banking | [Design](design.md) | [Contracts and tests](../shared-contracts/teller-approval.md)

Require independent decisions and make the outcome of execution observable separately from authorization.

[Business objective BR-APR](../../01-product/business-requirements.md) · [Rule RULE-APR and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> No self-approval, bulk decisions or bypass of financial checks. Use fixed sequential workflows. Only the first valid decision per stage and revision succeeds.

## Employee review inbox

On a build including US03-05, sign in to the employee gateway and open **Approvals** on the authenticated dashboard. The preview workspace remains separate. Inspect a pending request, compare the evidence and deadline, then claim it. A competing claim refreshes the queue. A rejection or closure decision needs a reason. An eligible OM can hand a claimed operations task to another eligible OM by employee number with a reason.

| Employee gateway path under `/api/v1/staff` | Behavior |
|---|---|
| GET /approvals | Use status PENDING, SUBMITTED, CORRECTIONS, PARTIAL, ESCALATIONS, HISTORY or FAILED and zero-based page. Each page contains up to 20 requests. |
| GET /approvals/{id} | Retrieve the business snapshot, events and deployed diagram for an authorized request. |
| POST /approvals/{id} | Send the displayed task and revision with CLAIM, REASSIGN, APPROVE, REJECT, RETURN, CANCEL or ESCALATE. Include reason and recipient when applicable. A stale task returns 409. |

[Core](../../../backend/core-banking-service/src/main/java/tech/harishr/nexusbank/core/approval/) binds each task to the existing submission. V015 installs the pinned Flowable 8.0.0 PostgreSQL scripts as the migrator. Preserve those scripts before a dependency upgrade. V016 stores the business snapshot and append-only events. The engine and domain changes share a transaction. Existing pending records are imported on employee startup and pending queue refresh, including externally verified staff recovery records. Recovery verification itself happens outside this inbox.

A destination BM approval starts an independent OM review. Only the latter can execute the transfer. A blocked move can therefore show APPROVED and FAILED together. A justified override after destination rejection starts a separate revision. Compare the original rejection with the proposal using the transfer history. For appointment delivery failures use **Retry invitation** in Staffing. Check deadlines on read and decision. See [execution and retry](#execution-and-retry) for the supported outcomes.

### Execution and retry

Open **Approvals → Failed** and inspect the decision and execution histories. The approval stays APPROVED when execution encounters a confirmed business blocker. After resolving the blocker, an independent Operations Manager can enter a reason and choose **Recheck and retry transfer**. The portal posts the revision, latest attempt number and reason to `/api/v1/staff/approvals/{id}/retry`. Refresh History after a conflict or an uncertain response.

[Execution](../../../backend/core-banking-service/src/main/java/tech/harishr/nexusbank/core/approval/Execution.java) locks the approved revision before dispatch. V019 stores the outcome, actor, timestamp and reason for each attempt. A technical database failure rolls back the transaction. Only confirmed failed transfers support this retry. A stale attempt, expired deadline, later transfer or existing completion blocks replay. Changed instructions require new review. An uncertain outcome requires reconciliation.

| Approved operation | What the execution status covers |
|---|---|
| Employee transfer | Assignment move and one outbox record after fresh checks. A retry uses the original transfer reference. |
| Appointment | Creation of the employee and applicable assignment. Invitation delivery is a separate post-commit action in Staffing. |
| Verified recovery | Completion of the existing provider recovery request. Fresh authenticator enrollment still belongs to the employee. |
| Branch closure | Approval moves the branch to CLOSING. AWAITING_CONFIRMATION remains until an OM clears the checklist and closes the branch. |

The confirmation path accepts a domain-authorized operation. There is no generic employee endpoint for confirming cash. Physical handover and frozen debit examples use synthetic operations until the teller, account and ledger modules exist.

### Corrections and deadlines

After claiming work, enter remarks and choose **Return for correction**. The maker can open **Corrections** and inspect the timeline. From **Submitted**, the maker can also revise live work or cancel with a reason. An externally verified recovery requires a new verification to change its evidence.

POST `/api/v1/staff/approvals/{id}/revisions` accepts the current task (returned_task when returned), revision, amendment and optional four-digit transfer destination code. The amendment replaces the appointment designation, closure reason or transfer reason, or adds an amended override justification. Other appointment details require cancellation and a fresh request. A corrected transfer uses a replacement business reference so each stage can record an independent decision. Inspect the previous revision to see its original evidence. No previous decision, claim or elapsed-time extension carries forward.

Flowable schedules a one-minute sweep. Startup also checks the original submission and deadline, including returned work. A reminder at 50% appears in the queue and timeline. At 80% the OM sees the item under **Escalations**. A checker can escalate earlier with a reason. Escalation leaves authority unchanged. Refresh the queue to see updates. At the deadline review is blocked even before the worker records expiry. Expiry closes the task and releases a pending appointment's branch obligation. No financial hold or external payment is handled by this employee workflow.

## FR-APR-01

Provide scoped queues, submitted requests, corrections, escalations, history and failed executions. Show related evidence, decision stages and deadlines.

**AC-APR-01** — Two concurrent checkers cannot advance one stage twice. A maker cannot approve through an override.

## FR-APR-02

Allow return with remarks. Restart approval after material edits and invalidate earlier decisions. Support reasoned rejection, cancellation, expiry and escalation.

**AC-APR-02** — After a changed amount the previous approval is unusable. Expiry releases an eligible pending hold and cannot auto-approve.

## FR-APR-03

Revalidate after final approval and trigger execution automatically except for required physical confirmation.

**AC-APR-03** — A newly frozen debit account prevents execution. The record shows approved and execution failed with the reason.
