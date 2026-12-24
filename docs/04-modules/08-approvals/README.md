# Approval management

[Module index](../README.md) | Core Banking | [Design](design.md) | [Contracts and tests](../shared-contracts/teller-approval.md)

Require independent decisions and make the outcome of execution observable separately from authorization.

[Business objective BR-APR](../../01-product/business-requirements.md) · [Rule RULE-APR and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> No self-approval, bulk decisions or bypass of financial checks. Use fixed sequential workflows. Only the first valid decision per stage and revision succeeds.

## Employee review inbox

On a build including US03-05, sign in to the employee gateway and open **Approvals** on the authenticated dashboard. The preview workspace remains separate. Inspect a pending request, compare the evidence and deadline, then claim it. A competing claim refreshes the queue. A rejection or closure decision needs a reason. An eligible OM can hand a claimed operations task to another eligible OM by employee number with a reason.

| Employee gateway path under `/api/v1/staff` | Behavior |
|---|---|
| GET /approvals | Use status PENDING, SUBMITTED, HISTORY or FAILED and zero-based page. Each page contains up to 20 requests. |
| GET /approvals/{id} | Retrieve the business snapshot, events and deployed diagram for an authorized request. |
| POST /approvals/{id} | Send the displayed task and revision with CLAIM, REASSIGN, APPROVE or REJECT. Include reason and recipient when applicable. A stale task returns 409. |

[Core](../../../backend/core-banking-service/src/main/java/tech/harishr/nexusbank/core/approval/) binds each task to the existing submission. V015 installs the pinned Flowable 8.0.0 PostgreSQL scripts as the migrator. Preserve those scripts before a dependency upgrade. V016 stores the business snapshot and append-only events. The engine and domain changes share a transaction. Existing pending records are imported on employee startup and pending queue refresh, including externally verified staff recovery records. Recovery verification itself happens outside this inbox.

A destination BM approval starts an independent OM review. Only the latter can execute the transfer. A blocked move can therefore show APPROVED and FAILED together. A justified override after destination rejection starts a separate revision. Compare the original rejection with the proposal using the transfer history. For appointment delivery failures use **Retry invitation** in Staffing. Check deadlines on read and decision. Automatic timers, corrections and general execution recovery follow in US03-06 and US03-07.

## FR-APR-01

Provide scoped queues, submitted requests, corrections, escalations, history and failed executions. Show related evidence, decision stages and deadlines.

**AC-APR-01** — Two concurrent checkers cannot advance one stage twice. A maker cannot approve through an override.

## FR-APR-02

Allow return with remarks. Restart approval after material edits and invalidate earlier decisions. Support reasoned rejection, cancellation, expiry and escalation.

**AC-APR-02** — After a changed amount the previous approval is unusable. Expiry releases an eligible pending hold and cannot auto-approve.

## FR-APR-03

Revalidate after final approval and trigger execution automatically except for required physical confirmation.

**AC-APR-03** — A newly frozen debit account prevents execution. The record shows approved and execution failed with the reason.
