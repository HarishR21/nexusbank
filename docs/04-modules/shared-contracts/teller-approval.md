# Teller and approval interfaces

Discussion 25 · Proposed HTTP and event contracts for [cash sessions](../07-teller-cash/README.md) and [independent approvals](../08-approvals/design.md). Use the Employee Portal BFF prefix `/api/v1`. Verify permission and resource scope in Core Banking on every call.

## HTTP operations

| Method and path | Caller and outcome |
|---|---|
| POST /teller-sessions | Teller requests opening allocation. Return pending session and approval references. |
| GET /teller-sessions/current | Teller sees their current drawer, session, movements and unresolved items. |
| POST /teller-sessions/{id}/movements | Teller requests a top-up or return. Require vault and drawer references, direction and amount. |
| POST /cash-movements/{id}/receipt | Receiving teller or branch manager confirms authorized movement. Return the existing journal on replay. |
| POST /teller-sessions/{id}/transactions | Teller submits a verified deposit or withdrawal. Return the confirmation step or pending approval reference. |
| POST /cash-transactions/{id}/confirm | Authorized teller confirms the approved or within-limit operation. Return committed journal and receipt references. |
| POST /teller-sessions/{id}/reconciliations | Teller submits total count and variance reason where needed. Return reconciliation or discrepancy reference. |
| POST /cash-discrepancies/{id}/adjustment-requests | Teller proposes the variance adjustment for manager investigation and decision. |
| GET /approvals | Filter authorized queues by status, type, date, branch, priority and assignment. Paginate results. |
| GET /approvals/{id} | Return scoped revision details, deadlines, history, evidence references and execution result. |
| POST /approvals/{id}/claim | Eligible checker claims the current task. |
| POST /approvals/{id}/reassign | Authorized manager supplies an eligible checker and reason. |
| POST /approvals/{id}/decisions | Current checker submits task ID, revision, decision and applicable remarks. |
| POST /approvals/{id}/revisions | Maker resubmits corrected details. Preserve superseded decisions. |
| POST /approvals/{id}/cancel | Authorized requester withdraws an eligible operation. |
| POST /approvals/{id}/retry | Authorized operator requests revalidation of a confirmed failed execution. |
| GET /approvals/{id}/diagram | Return the authorized process definition and stage markers for this instance. |

Use stable operation keys for retries and expected versions for concurrent updates. Return 202 for pending workflow actions, 403 for unauthorized access, 409 for a lost claim, stale revision or invalid state and 422 for invalid amounts or failed business rules.

## Events and screens

Publish committed changes through the transactional outbox. Include event ID, business reference, version, time and correlation ID. Keep evidence, private notes and raw customer details out of messages.

| Event | Intended behavior |
|---|---|
| `approval.requested`, `approval.escalated` | Notify eligible staff and refresh queue counts. |
| `approval.decided`, `approval.expired` | Refresh the request timeline and notify the requester. A decision alone does not confirm execution. |
| `approval.execution.failed` | Show the sanitized cause in the failed execution queue. |
| `cash.discrepancy.detected` | Notify the assigned branch manager. |
| `teller.session.closed` | Refresh branch cash and session summaries. |
| `transaction.completed` | Reuse the ledger event for the customer's receipt and notification. |

The teller workspace shows opening cash, current drawer balance, deposits, withdrawals, allocation requests, pending confirmations and reconciliation. The manager sees vault movements and discrepancies. Approval tabs cover pending decisions, submitted requests, corrections, partial approvals, escalations, failures and history. The OM monitoring screen shows workload, overdue stages and execution failures without granting new decision privileges.

## Workflow viewer

Use the read-only bpmn-js viewer in Angular. Load the process version tied to the request. Highlight completed stages in green, current stages in amber, rejected stages in red and upcoming stages in grey. Provide text labels and a keyboard-accessible ordered timeline including return, cancellation and expiry outcomes. Keep the timeline usable if the diagram fails to load. Do not expose process variables, editing, deployment controls or unrestricted access to the Flowable engine.

## Verification scenarios

| Requirement | Test |
|---|---|
| FR-LED-02 | Compete for two opening sessions. Only one succeeds. Check deposits and withdrawals one paisa below, at and above each threshold. Insufficient drawer cash cannot debit the customer. |
| FR-LED-02 | Approve a withdrawal then freeze the account before teller confirmation. Reject execution. Replay a committed confirmation and verify one financial effect. |
| FR-LED-03 | Block close with pending work. Test both shortage and surplus, rejected adjustment, corrected count and duplicate vault receipt. Exactly one return journal settles a positive drawer. |
| FR-APR-01 | Race two claims, then reassign. Only the eligible current checker can decide. Deny the maker even with an override request. |
| FR-APR-02 | Edit the amount after stage one. Reject the prior task and require renewed approval. Advance time across reminder, escalation and expiry while offline. No overdue action executes. |
| FR-APR-03 | Fail execution after approval. A controlled retry checks the original operation and cannot duplicate a journal or cash handover. |
| Portal accessibility | Compare diagram labels with the stage history. Verify that an unavailable viewer leaves the same decisions accessible through the timeline. |

Exercise financial and workflow transaction boundaries with PostgreSQL and Flowable integration tests. Use MockMvc for scope checks, Vitest for status rendering and Playwright for independent teller and manager sessions.
