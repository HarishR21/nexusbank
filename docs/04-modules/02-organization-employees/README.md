# Organization and employees

[Module index](../README.md) | Core Banking | [Data model](data-model.md) | [Contracts and tests](contracts.md)

Separate branch operations from head-office oversight and preserve responsibility during transfers.

[Business objective BR-ORG](../../01-product/business-requirements.md) · [Rule RULE-ORG and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> Head office holds the treasury and has no customer accounts. Maintain at least two active Operations Managers (OMs), one active Branch Manager (BM) per active branch and one fixed role per employee. Assume BM availability.

## Operating model

Core Banking owns the organization and employee features. See the [schema and ER diagram](data-model.md), [interfaces, screens and tests](contracts.md) and [authorization matrix](../../02-requirements/authorization-matrix.md). Route names and implementation details are design proposals.

| Unit | Staff | Responsibilities |
|---|---|---|
| HEAD_OFFICE | Operations Managers, Risk Analysts and Auditors | Treasury, policy, bank-wide investigation and oversight. No customer accounts. |
| RETAIL_BRANCH | Branch Manager, Banking Officers and Tellers | Customer service, accounts, vault and cash operations |

Each employee keeps the role assigned at creation. Transfers preserve employee number, role and identity. The designation is descriptive and grants no permissions. [FS-16](../../01-product/future-scope.md#organization-and-employees) defers promotions and role changes. Payroll, attendance, leave, performance appraisal and recruitment remain outside scope.

## Branch lifecycle

```mermaid
stateDiagram-v2
    [*] --> Draft
    Draft --> Active: OM verifies manager and setup
    Active --> Suspended: OM suspends
    Suspended --> Active: OM revalidates
    Active --> Closing: BM requests and OM approves
    Suspended --> Closing: Approved closure
    Closing --> Closed: Final checks pass
    Closed --> [*]
```

Apply this workflow to retail branches. Allow staffing before activation. In Closing, prevent new assignments and customer business while existing responsibilities are transferred. Keep the manager responsible for the handover until the final assignment ends. Recheck active accounts, open cash sessions, vault balances, staff, pending work and customer home-branch references before closure. Preserve prior records. Define detailed suspension effects on digital transactions during account design.

## Employee lifecycle

```mermaid
stateDiagram-v2
    [*] --> PendingApproval: BM requests officer or teller
    PendingApproval --> PendingActivation: OM approves
    PendingApproval --> [*]: Request rejected
    [*] --> PendingActivation: Authorized direct creation
    PendingActivation --> Active: Invitation and MFA completed
    Active --> Suspended
    Suspended --> Active: Authorized reinstatement
    Active --> Resigned
    Active --> Terminated
    Suspended --> Terminated
```

Pending approval belongs to the creation request. Only approved or directly authorized creation allocates an employee number and starts [identity provisioning](../01-identity-access/README.md#employee-activation). An OM can create a branch manager or head-office employee. Appointing an additional OM requires a different OM's approval. Provision the initial two OMs through [bootstrap](../../03-architecture/decisions/0009-migrations-and-initialization.md).

Preserve appointments and employment history permanently. Suspension immediately blocks employee actions. Resignation and termination close the current assignment and revoke access. Reject transitions that would leave fewer than two active OMs or an active branch without its manager. Check these invariants again under lock at commit.

## Transfers and manager replacement

1. A source BM requests transfer of an assigned officer or teller to another active retail branch. Record the reason and current assignment.
2. The destination BM reviews first. The OM reviews second. A rejection, expiry or cancellation leaves the assignment unchanged. Any permitted override follows the documented independent approval rules.
3. At final approval, recheck the source assignment, employee status, destination and unresolved duties. Block execution while a teller has an open drawer. End the old assignment and start the new one at the same instant. Record the outcome, audit and outbox entries atomically.
4. Invalidate old access and require fresh authorization for the new branch. A stale session cannot exercise the previous branch's permissions even when event delivery is delayed.

An OM replaces a manager with an eligible employee who already has the Branch Manager role. Verify activation readiness before switching appointments. Close the outgoing assignment and open the replacement in one transaction. Preserve both roles and revoke superseded branch access. Never leave another active branch without its manager. A manager without a current appointment has no branch authority.

## FR-ORG-01

Provision two initial OMs. Allow OMs to create branches, appoint managers, manage staff and approve branch requests for officers and tellers.

**AC-ORG-01** — Reject deactivation that leaves one active OM. Reject branch activation without a BM or a second concurrent BM appointment.

## FR-ORG-02

Maintain Draft, Active, Suspended, Closing and Closed branch states. Block permanent closure with active accounts, assigned employees or outstanding responsibilities.

**AC-ORG-02** — A closure attempt with one open responsibility fails. After reassignment and approval the branch closes and keeps its history.

## FR-ORG-03

Route staff transfers from the source BM through the destination BM and OM. Record assignments, decisions and justified overrides.

**AC-ORG-03** — An accepted destination decision alone leaves the employee in the original branch. Final approval changes access and invalidates prior sessions.
