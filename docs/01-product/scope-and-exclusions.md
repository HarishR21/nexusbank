# Scope and exclusions

| Area | Included | Excluded |
|---|---|---|
| Customers | Individual retail customers, online and branch-assisted onboarding, simulated KYC, corrections | Joint and corporate accounts, government verification, periodic KYC renewal |
| Products | Fixed Savings and Current accounts, versioned terms, INR | Product builder, loans, term and recurring deposits, overdrafts, foreign exchange, tax calculations |
| Money | Cash, internal payments, generic simulated external processor, full reversals | Real money or payment networks, individual UPI, NEFT, IMPS or RTGS channels, partial reversals |
| Staff | Head office, branches, fixed roles, transfers, approval queues | System Administrator role, custom roles, payroll, acting managers, leave and holiday scheduling |
| Risk and support | Weighted rules, investigations, disputes, ticket conversations | ML detection, live chat, dynamic rule and workflow builders |
| Identity and communication | Bank identities, in-app and email notifications, simulated mobile verification | Social login, paid SMS, browser push, marketing campaigns |
| Analytics | Predefined reports, PDF and CSV, spending summaries | Custom report builders, Excel export, budgeting and financial advice |

Operate at any hour. Existing development and production pipelines remain distinct. No separate demo deployment, demo database, alternate rules or special approval bypass. Use only synthetic banking and identity data.

## Future scope

The [future-scope register](future-scope.md) tracks deferred database, hosting and operational work alongside conditional technology choices. The current scope retains persistent storage, versioned schema changes, reproducible synthetic data and handling of interrupted business operations.
