# ADR 0009 — Flyway migrations and database initialization

**Accepted for design · Discussion 19.5.** Keep schema evolution, operational bootstrap and synthetic workloads independently runnable. The [Core Banking configuration](../../../backend/core-banking-service/src/main/resources/application.yaml) enables Flyway and Hibernate validation. The full service layout, bootstrap, generator and CI checks below are planned.

## Ownership and migration order

Core Banking, Customer Service, Notification Service and Payment Simulator each own a Flyway history in their [service database](0005-database-ownership.md). The gateway has no relational migrations. Keycloak manages its own database.

Use SQL by default under each application's `src/main/resources/db/migration/` directory. Group files by domain and allocate sequential versions across the entire service. Separate services may reuse a version. Directory names organize files and confer no execution order.

Example Core Banking migrations

```text
db/migration/
├── foundation/V001__create_domain_schemas.sql
├── organization/V002__create_branches.sql
├── organization/V003__create_employees.sql
├── banking/V004__create_accounts.sql
├── banking/V005__add_account_restrictions.sql
├── finance/V006__create_chart_of_accounts.sql
├── finance/V007__create_journal_entries.sql
└── finance/V008__create_journal_lines.sql
```

Keep applied versioned files immutable. Resolve branch version collisions before deployment. Correct deployed changes with a new forward migration. Use repeatable scripts such as `R__financial_summary_view.sql` only for replaceable views or compatible functions. Keep prerequisite objects in versioned migrations when later migrations depend on them.

## Schema management

| Concern | Planned owner and behavior |
|---|---|
| Database provisioning | Provision databases, service roles, migration credentials and the history schema before the first Flyway run. Keep the migration role separate from [runtime permissions](0008-auditing-indexing-integrity.md#database-roles-and-immutable-records). |
| Flyway | Target the `migration` schema for history, qualify domain objects explicitly, enable validation on migrate and disable clean outside disposable test environments. |
| Hibernate | Keep `ddl-auto: validate` and `open-in-view: false`. Map selected Envers revisions into `audit`. |
| Framework tables | Target `flowable` for BPMN and DMN, `batch` for Spring Batch and `quartz` for Quartz where supported. Verify schema qualification, initialization order and upgrades against selected framework versions. |

Prefer versioned migrations for framework-owned tables when supported. Assign exactly one initializer per table set. Disable competing automatic initializers once the selected migration path has passed an upgrade test.

## First startup and restarts

1. Provision each database and run its Flyway migrations. Load fixed reference values such as product types and transaction categories through versioned SQL. Keep [role and permission mappings](../../04-modules/01-identity-access/data-model.md#role-ownership) in Java.
2. Validate mappings before accepting application work. Verify the required Keycloak integration and provision the two initial Operations Manager identities through the bootstrap process.
3. Apply missing initial bank settings. Preserve approved changes on subsequent starts. Record opening capital through the balanced ledger workflow using a stable, unique initialization reference.
4. Mark the bank ready once required initialization has succeeded. On interruption, resume from verified state. Reconcile existing identity references before retrying provisioning. A repeat or concurrent bootstrap must never duplicate opening capital, staff or configuration.
5. Generate sample records only on explicit request. Use the same banking rules and approval constraints as ordinary application operations.

## Synthetic workloads

Use a PowerShell entry point for a Java Datafaker generator. Accept the target environment, dataset size, random seed and reference date. Run against an explicitly selected synthetic dataset. Avoid clearing existing records as a side effect of startup or generation.

| Size | Customers | Accounts | Transactions | Purpose |
|---|---:|---:|---:|---|
| Small | 50 | 75 | 1,000 | Routine local checks |
| Standard | 1,000 | 1,500 | 100,000 | Agreed 12-month performance baseline |
| Large | 5,000 | 7,500 | 500,000 | Optional query and index analysis |

The standard workload also follows [NFR-DATA-01](../../02-requirements/non-functional-requirements.md#142-performance-and-scalability). Generate balanced postings. A deliberate reconciliation discrepancy can use a mismatched teller count while keeping journal entries balanced.

## CI acceptance checks

Use PostgreSQL Testcontainers to exercise each application-owned migration history. Report the affected service and failing version when validation fails.

| Test | Expected result |
|---|---|
| Empty database and previous supported schema | Both reach the same schema version and pass Hibernate validation. The upgrade preserves existing business records. |
| Duplicate migration version or changed applied checksum | Validation fails before deployment. |
| Reference data and ordinary startup | Required lookup values exist once. No synthetic customers or transactions are generated automatically. |
| Bootstrap twice or restart after interruption | Two initial OMs, one opening-capital journal and no overwritten business settings. |
| Runtime credentials | Service operations succeed while schema changes, cross-service database access and mutation of posted records fail. |
| Database safeguards | Commit a balanced journal. Reject an unbalanced journal at commit and verify rollback. Exercise conditional uniqueness under concurrent requests. |
