# 02 · Organization and employees

Separate branch operations from head-office oversight and preserve responsibility during transfers.

[Business objective BR-ORG](../01-product/business-requirements.md) · [Rule RULE-ORG and parameters](../02-requirements/business-rules.md) · [Access and approvals](../02-requirements/authorization-matrix.md) · [SRS](../02-requirements/software-requirements-specification.md)

> Head office holds the treasury and has no customer accounts. Maintain at least two active Operations Managers (OMs), one active Branch Manager (BM) per active branch and one fixed role per employee. Assume BM availability.

## FR-ORG-01

Provision two initial OMs. Allow OMs to create branches, appoint managers, manage staff and approve branch requests for officers and tellers.

**AC-ORG-01** — Reject deactivation that leaves one active OM. Reject branch activation without a BM or a second concurrent BM appointment.

## FR-ORG-02

Maintain Draft, Active, Suspended, Closing and Closed branch states. Block permanent closure with active accounts, assigned employees or outstanding responsibilities.

**AC-ORG-02** — A closure attempt with one open responsibility fails. After reassignment and approval the branch closes and keeps its history.

## FR-ORG-03

Route staff transfers from the source BM through the destination BM and OM. Record assignments, decisions and justified overrides.

**AC-ORG-03** — An accepted destination decision alone leaves the employee in the original branch. Final approval changes access and invalidates prior sessions.
