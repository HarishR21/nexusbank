# Functional modules

Use this index to find the owning service, its business rules, design and verification scenarios. The [software requirements specification](../02-requirements/software-requirements-specification.md) retains 13 discovery groups and 48 requirement IDs. The 16 folders below follow the design sequence. Folder numbers are navigation aids, independent of requirement IDs and release order.

[Simulation scope (SCP)](../02-requirements/simulation-scope.md) | [Traceability](../02-requirements/requirements-traceability.md) | [Business rules](../02-requirements/business-rules.md) | [Permissions](../02-requirements/authorization-matrix.md) | [Service boundaries](../03-architecture/decisions/0001-service-boundaries.md)

| Module | Service | Requirement group or subset | Design and verification |
|---|---|---|---|
| [01 Identity and access](01-identity-access/README.md) | Gateway and identity owners | IAM | [Data model](01-identity-access/data-model.md), [contracts and tests](01-identity-access/contracts.md) |
| [02 Organization and employees](02-organization-employees/README.md) | Core Banking | ORG | [Data model](02-organization-employees/data-model.md), [contracts and tests](02-organization-employees/contracts.md) |
| [03 Onboarding and KYC](03-onboarding-kyc/README.md) | Customer Service | ONB | [Data model](03-onboarding-kyc/data-model.md), [contracts and tests](03-onboarding-kyc/contracts.md) |
| [04 Customer management](04-customer-management/README.md) | Customer Service | ONB, SRV, IAM | [Data model](04-customer-management/data-model.md), [contracts and tests](04-customer-management/contracts.md) |
| [05 Account management](05-accounts/README.md) | Core Banking | ACC | [Design](05-accounts/design.md), [contracts and tests](shared-contracts/account-ledger.md) |
| [06 Ledger and treasury](06-ledger-treasury/README.md) | Core Banking | LED-01, LED-04 | [Design](06-ledger-treasury/design.md), [contracts and tests](shared-contracts/account-ledger.md) |
| [07 Teller and cash management](07-teller-cash/README.md) | Core Banking | LED-02, LED-03 | [contracts and tests](shared-contracts/teller-approval.md) |
| [08 Approval management](08-approvals/README.md) | Core Banking | APR | [Design](08-approvals/design.md), [contracts and tests](shared-contracts/teller-approval.md) |
| [09 Beneficiaries and transfers](09-transfers/README.md) | Core Banking | TRF | [Design](09-transfers/design.md), [contracts and tests](shared-contracts/payment.md) |
| [10 Payment simulator](10-payment-simulator/README.md) | Payment Simulator | TRF-03 | [contracts and tests](shared-contracts/payment.md) |
| [11 Fraud detection and disputes](11-risk-disputes/README.md) | Core Banking | RSK | [Design](11-risk-disputes/design.md), [contracts and tests](11-risk-disputes/contracts.md) |
| [12 Interest, charges and reconciliation](12-finance/README.md) | Core Banking | FIN | [Design](12-finance/design.md), [operations and tests](12-finance/operations.md) |
| [13 Customer service requests](13-service-requests/README.md) | Customer Service | SRV | [Design](13-service-requests/design.md), [contracts and tests](shared-contracts/service-notification.md) |
| [14 Notifications](14-notifications/README.md) | Notification Service | NTF | [Design](14-notifications/design.md), [contracts and tests](shared-contracts/service-notification.md) |
| [15 Reporting and statements](15-reporting/README.md) | Core Banking | RPT-01 to 03 | [Design](15-reporting/design.md), [contracts and tests](shared-contracts/reporting-audit.md) |
| [16 Audit management](16-audit/README.md) | Core Banking | RPT-04, RPT-05 | [contracts and tests](shared-contracts/reporting-audit.md) |

## Maintaining a module

Use the [implementation roadmap](../05-delivery/implementation-roadmap.md) to find the delivery phase. For example, the teller module is folder 07, implements FR-LED-02 and FR-LED-03 and first appears in release v0.5.0.

Start with its README. Keep lifecycle rules and any combined requirement group in one place. For example, the ledger README holds all LED clauses and the teller README links to its two clauses. Reporting and audit share RPT. The simulator implements TRF-03. Customer management spans onboarding, profile and identity requirements.

Keep module-specific design, data and interfaces beside the README. Use [shared contracts](shared-contracts/README.md) when one contract covers multiple modules. Change both consumers together and preserve FR and AC identifiers in the traceability matrix.
