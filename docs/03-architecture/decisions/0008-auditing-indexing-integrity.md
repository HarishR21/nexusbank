# ADR 0008 — Auditing, indexing and data integrity

**Accepted for design · Discussion 19.4.** Apply these decisions to application-owned PostgreSQL databases. The checks below guide future migrations and integration tests.

## Audit responsibilities

| Mechanism | Question answered | Scope |
|---|---|---|
| Spring Data auditing | Who created or last changed this row, and when? | Mutable entities using the [common metadata](0006-database-conventions.md#entity-metadata) |
| Hibernate Envers | Which values changed between revisions? | Customer profiles, employees, branches, account configuration, rates, charges, limits, fraud rules and beneficiaries |
| Business audit module | Why did this action happen, who authorized it and what was the result? | [Auditable actions](../../04-modules/15-reporting/README.md#fr-rpt-04), including sensitive reads, exports, approvals, overrides and financial corrections |

Keep frequently changing balance fields, ledger entries, delivery attempts, outbox rows and OTPs out of Envers. Audit only selected configuration fields if an entity also carries balances. Exclude secrets and protect sensitive values in revisions as well as current records.

Record a successful business change and its audit entry in the owning service's local transaction. Correlate records across services by request ID. A rejected action needs an outcome record even if the business transaction rolls back. Never leave a success record for a failed posting. Identify automated actions by the system actor and job execution reference.

## Database roles and immutable records

Each application-managed database has separate runtime and migration credentials. The migration role owns schema changes. The runtime role receives only necessary data privileges. Keep migration credentials out of normal request processing. Keycloak retains its own schema management.

Grant insert and authorized read access to append-only audit and posted ledger records. Deny application updates, deletes and truncation. Where draft and posted records share storage, use targeted triggers to prevent changing or deleting posted records and adding lines to a finalized journal. Keep mutable processing state separate. Correct a posting through a linked, independently approved reversal.

## Integrity checks

1. Validate positive transaction amounts, sufficient available funds and balanced journals in the domain before posting.
2. Enforce required values, unique business numbers, scoped idempotency keys, valid statuses and local references with database constraints. Require nonnegative customer balances and holds, with held funds no greater than the ledger balance.
3. Use a deferred constraint trigger to validate the final state of each affected posted journal before commit. Include the transition to posted so an empty journal cannot bypass the check. Require debit and credit lines with equal positive totals. Coordinate writes to the same journal under a consistent lock. Fail the whole transaction on imbalance.
4. Reconcile independently after posting. Route discrepancies to investigation and approved correction. See the [financial requirements](../../04-modules/12-finance/README.md).

## Index selection

Choose B-tree indexes from actual filter and ordering patterns. Avoid duplicating indexes already provided by a primary key or unique constraint.

| Access pattern | Candidate index or rule |
|---|---|
| Customer's accounts | Customer ID |
| Account transaction history | Account ID, descending posting time, descending ID to match the cursor |
| Pending approvals by branch | Branch ID and creation time restricted to pending rows |
| Concurrent session opening | Unique teller ID for active sessions |
| Branch manager appointments | Unique branch ID for active branch managers |
| Primary account selection | Unique customer ID for primary accounts |
| Transaction disputes | Unique transaction ID for open dispute states |
| Nominee replacement | Unique account ID for active nominees |

Partial unique indexes enforce at most one matching row. Validate required presence separately, such as an active branch having a manager. Define predicates against actual lifecycle states in the migrations.

## Verification

- Use PostgreSQL integration tests to commit balanced and unbalanced journals. Verify that rejected commits leave no partial postings, balance changes, success audits or outbox events.
- Race two requests for the same conditional uniqueness slot. Confirm one winner, then verify that completing the lifecycle allows a valid replacement.
- Check runtime-role permissions and verify that a correction leaves original journal lines intact. Compare a rate revision with its maker, checker and reason in the audit history.
- Review frequent statements with `pg_stat_statements` and compare representative reads with `EXPLAIN (ANALYZE, BUFFERS)` before and after indexing the synthetic dataset. Record execution time, rows, scans and buffer use. Account for write cost when retaining an index.

See [future database work](../../01-product/future-scope.md#database-and-persistence) for partitioning and conditional index choices.
