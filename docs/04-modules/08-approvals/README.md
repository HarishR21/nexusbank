# Approval management

[Module index](../README.md) | Core Banking | [Design](design.md) | [Contracts and tests](../shared-contracts/teller-approval.md)

Require independent decisions and make the outcome of execution observable separately from authorization.

[Business objective BR-APR](../../01-product/business-requirements.md) · [Rule RULE-APR and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> No self-approval, bulk decisions or bypass of financial checks. Use fixed sequential workflows. Only the first valid decision per stage and revision succeeds.

## FR-APR-01

Provide scoped queues, submitted requests, corrections, escalations, history and failed executions. Show related evidence, decision stages and deadlines.

**AC-APR-01** — Two concurrent checkers cannot advance one stage twice. A maker cannot approve through an override.

## FR-APR-02

Allow return with remarks. Restart approval after material edits and invalidate earlier decisions. Support reasoned rejection, cancellation, expiry and escalation.

**AC-APR-02** — After a changed amount the previous approval is unusable. Expiry releases an eligible pending hold and cannot auto-approve.

## FR-APR-03

Revalidate after final approval and trigger execution automatically except for required physical confirmation.

**AC-APR-03** — A newly frozen debit account prevents execution. The record shows approved and execution failed with the reason.
