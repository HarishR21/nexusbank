# Detailed design sequence

The [functional specification](../02-requirements/software-requirements-specification.md) groups requirements into 13 discussions. The 16 design topics below split some of those groups by responsibility. Existing requirement IDs stay stable. The sequence guides design discussions and does not require services to be built in this order.

| Order | Design topic | Starting requirements |
|---|---|---|
| 01 | Identity and access management | [IAM](11-iam.md), [authorization matrix](../02-requirements/authorization-matrix.md), [data model](identity-data-model.md), [interfaces and tests](identity-contracts.md) |
| 02 | Organization and employee management | [ORG](02-org.md), [data model](organization-data-model.md), [interfaces and tests](organization-contracts.md) |
| 03 | Customer onboarding and KYC | [ONB](03-onb.md), [data model](onboarding-data-model.md), [interfaces and tests](onboarding-contracts.md) |
| 04 | Customer management | [Lifecycle and permissions](customer-management.md), [data model](customer-data-model.md), [interfaces and tests](customer-contracts.md) |
| 05 | Account management | [ACC](04-acc.md), [account design](account-design.md), [interfaces and tests](account-ledger-contracts.md) |
| 06 | Financial ledger and treasury | [LED](05-led.md), [ledger and treasury design](ledger-treasury-design.md), [interfaces and tests](account-ledger-contracts.md) |
| 07 | Teller and cash management | [LED](05-led.md), [session and data design](teller-design.md), [interfaces and tests](teller-approval-contracts.md) |
| 08 | Approval management | [APR](07-apr.md), [workflow and data design](approval-design.md), [interfaces and tests](teller-approval-contracts.md) |
| 09 | Beneficiaries and transfers | [TRF](06-trf.md), [transfer design](transfer-design.md), [interfaces and tests](payment-contracts.md) |
| 10 | Payment simulator | [Simulator design](payment-simulator.md), [interfaces and tests](payment-contracts.md), [service communication](../03-architecture/decisions/0002-service-communication.md) |
| 11 | Fraud detection and disputes | [RSK](08-rsk.md), [risk and dispute design](risk-design.md), [interfaces and tests](risk-contracts.md) |
| 12 | Interest, charges and reconciliation | [FIN](09-fin.md), [financial processing and data](finance-design.md), [jobs, interfaces and tests](finance-operations.md) |
| 13 | Customer service requests | [SRV](10-srv.md), [ticket design](ticket-design.md), [interfaces and tests](service-notification-contracts.md) |
| 14 | Notifications | [NTF](12-ntf.md), [notification design](notification-design.md), [interfaces and tests](service-notification-contracts.md) |
| 15 | Reporting and statements | [RPT](13-rpt.md), [reports and statements](reporting-design.md), [interfaces and tests](reporting-audit-contracts.md) |
| 16 | Audit management | [RPT](13-rpt.md), [audit design](audit-design.md), [interfaces and tests](reporting-audit-contracts.md), [integrity](../03-architecture/decisions/0008-auditing-indexing-integrity.md) |

For each topic, connect the requirements to the owning service, permissions, business rules, workflows and state transitions. Document entities, columns, relationships and ER diagrams alongside API and event contracts, portal screens and verification scenarios. Mark proposed decisions separately from accepted ones.
