# NexusBank software requirements specification

Functional baseline v1 · 13 discussions · 48 functional requirements

This specification covers the Customer Portal, Employee Portal, shared banking backend, identity integration and simulated external processor. Each FR clause specifies required behavior. Its paired AC is a verification scenario. Apply the [shared rules](business-rules.md) and [authorization matrix](authorization-matrix.md) throughout. See the [traceability matrix](requirements-traceability.md) for coverage.

| Discussion | Specification | Requirements |
|---|---|---:|
| 01 | [Banking simulation](simulation-scope.md) | 2 |
| 02 | [Organization and employees](../04-modules/02-organization-employees/README.md) | 3 |
| 03 | [Onboarding and KYC](../04-modules/03-onboarding-kyc/README.md) | 3 |
| 04 | [Accounts and balances](../04-modules/05-accounts/README.md) | 4 |
| 05 | [Ledger and cash](../04-modules/06-ledger-treasury/README.md) | 4 |
| 06 | [Transfers and beneficiaries](../04-modules/09-transfers/README.md) | 5 |
| 07 | [Approvals](../04-modules/08-approvals/README.md) | 3 |
| 08 | [Fraud and disputes](../04-modules/11-risk-disputes/README.md) | 4 |
| 09 | [Interest, charges and reconciliation](../04-modules/12-finance/README.md) | 4 |
| 10 | [Customer service](../04-modules/13-service-requests/README.md) | 4 |
| 11 | [Identity and access](../04-modules/01-identity-access/README.md) | 4 |
| 12 | [Notifications and communication](../04-modules/14-notifications/README.md) | 3 |
| 13 | [Reporting, statements and audit](../04-modules/15-reporting/README.md) | 5 |

## Opening a banking relationship

```mermaid
flowchart TD
    A[Verified online applicant] --> C[Branch queue]
    B[Officer enters assisted application] --> C
    C --> D[Officer verifies synthetic KYC]
    D -->|Correction| E[Revise with history]
    E --> D
    D -->|Verified| F[Branch Manager decision]
    F -->|Rejected| G[Retain reasons and allow reapplication]
    F -->|Approved| H[Record pending customer and request first account]
    H --> J{Account confirmed?}
    J -->|Yes| I[Complete onboarding and upgrade access or offer activation]
    J -->|Uncertain| K[Query Core by application reference]
    K --> J
    J -->|Rejected| L[Resolve before activation]
```

Use generated business identifiers for customers, accounts, branches, simulated IFSC, employees and applications independently of database keys. Login activation is optional for assisted customers.

## Authorizing and settling a transfer

```mermaid
flowchart TD
    A[Validate parties, limits, fees and authorization] --> B{Risk decision}
    B -->|Block| C[Reject and alert]
    B -->|Review| D[Reserve once and investigate]
    D -->|Declined| E[Reject and release eligible hold]
    D -->|Cleared| F{Approval needed?}
    B -->|Allowed or verified| F
    F -->|Yes| G[Ensure hold and await checker]
    G -->|Approved| H[Revalidate before execution]
    G -->|Rejected or expired| E
    F -->|No| H
    H -->|Invalid| I[Record failure and release eligible hold]
    H -->|Internal| J[Atomic balanced posting]
    H -->|External| K[Ensure hold and submit once]
    K -->|Uncertain| L[Keep hold and reconcile]
    L -->|Confirmed| M{Outcome}
    K -->|Confirmed| M
    M -->|Success| N[Settle once and consume reservation]
    M -->|Failure| O[Release reservation without charge]
```

Track initiated, pending authorization, review, approval, processing, pending settlement, completed, failed, rejected, cancelled, expired and reversed states. A reversal links back to the immutable completed transaction.

## Approval and execution

Track draft, pending, partially approved, correction required, approved, rejected, cancelled and expired decisions independently from execution (not started, processing, executed or failed). Keep request ID, type, subject, initiating person and branch, evidence, revisions, stage history, timestamps, deadline and execution result. An external settlement may remain uncertain even after a workflow decision.

## Portal workspaces

| Audience | Primary view |
|---|---|
| Applicant | Application status, revisions and required evidence |
| Customer | Balances, restrictions, recent movements, analytics, schedules, service tickets and notifications |
| Banking Officer | Assigned verifications, branch queue and overdue work |
| Teller | Session, drawer, receipts, withdrawals and reconciliation |
| Branch Manager | Approvals, performance, staff, cash and escalations |
| Risk Analyst | Alerts, risk distribution, investigations and assessment preview |
| Operations Manager | Bank-wide financial position, treasury, comparisons, operations and failures |
| Auditor | Audit search, discrepancies, findings and evidence |

## Notification coverage

Send customer in-app and email updates for application decisions and corrections, account changes, cash activity, transfers including failures and holds, beneficiaries, restrictions, tickets, disputes, statement availability and security changes. Interest and fee email is optional. Registration verification uses email. Alert employees about assigned work, pending decisions, escalations, cash issues, critical fraud, failed jobs, reconciliation discrepancies and findings.

## Design items to resolve

Set risk sampling windows, remaining expiry values and escalation intervals, and the large-report cutoff before implementing the related policies. See [cash thresholds](business-rules.md#teller-cash-limits), [identity verification policies](../04-modules/01-identity-access/README.md#verification-policies) and the [authorization matrix](authorization-matrix.md). The [non-functional requirements](non-functional-requirements.md) define performance targets, accessibility, on-demand operation and testing. The [technology baseline](../03-architecture/technology-baseline.md) tracks planned integration work.
