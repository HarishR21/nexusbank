# ADR 0006 — Identifiers, naming and data types

**Accepted for design · Discussion 19.2.** Apply these conventions to application-owned tables within the [service databases](0005-database-ownership.md). Preserve framework-managed schemas and identifiers.

## Identity

Generate UUID v7 identifiers in Java before persistence. Map Java `UUID` to PostgreSQL `uuid`. Use the owning service's identifier unchanged in cross-service references. Select and test the generator against Java 25 before implementation. Use explicit timestamps and business dates for ordering and financial periods.

Keep customer numbers, account numbers, employee IDs, branch codes and application, transaction, service request, dispute and approval references separate from primary keys. Generate each in its owning service using a sequence and formatting policy. Store formatted values as strings with uniqueness constraints. Preserve leading zeros and keep account numbers unchanged when the servicing branch changes.

For example, `banking.accounts.id` is the account UUID, `account_number` is the displayed number and `customer_id` is the UUID issued by Customer Service. An account creation retry must return the original identifiers.

## SQL names

Use lowercase snake_case, singular domain schemas and plural application tables. Use `id` for primary keys, `<entity>_id` for references, predicates such as `is_primary` for booleans, `_at` for instants and `_date` for business dates.

| Object | Example |
|---|---|
| Primary key | `pk_accounts` |
| Foreign key | `fk_accounts_branch` |
| Unique constraint | `uk_accounts_account_number` |
| Check constraint | `ck_accounts_ledger_balance` |
| Index | `idx_transfers_account_status` |
| Sequence | `seq_account_number` |

## Storage conventions

| Data | PostgreSQL | Java and semantics |
|---|---|---|
| Posted amounts, fees, holds and balances | `numeric(19,2)` | `BigDecimal`. Reject unsupported input precision before persistence. |
| Annual interest rate | `numeric(9,6)` | `BigDecimal` percentage. Divide 3.500000 by 100 to obtain the factor 0.035. |
| Unposted accrual | `numeric(28,12)` | Retain decimal precision through aggregation. Round the final credit to paise using `HALF_EVEN`. |
| Currency | `char(3)` | Enum or value object restricted to INR |
| Event, expiry and execution instants | `timestamptz` | `Instant`. Use UTC for backend and database sessions. |
| Birth and posting dates | `date` | `LocalDate`. Derive banking dates and schedules in Asia/Kolkata independently of record creation time. |
| Fixed statuses | `varchar` with a check constraint | `@Enumerated(EnumType.STRING)`. Coordinate enum and constraint changes via Flyway. Use reference tables for configurable values. |
| Semi-structured metadata | `jsonb` | Redacted audit snapshots, event payloads, template parameters, risk evidence or sanitized processor responses |

Keep customer identity, account ownership, ledger lines, amounts and approval state relational. Never use binary floating point for money. Apply the [business rules](../../02-requirements/business-rules.md) for interest, currency and timing.

## Entity metadata

For mutable entities, use a JPA `@MappedSuperclass` with Spring Data auditing. Map `created_at` and `updated_at` to instants, `created_by` and `updated_by` to actor UUIDs and `version` to a `bigint` annotated with `@Version`. Define how scheduled work identifies its system actor during audit design. Give immutable journal and audit records creation and provenance fields appropriate to append-only history.

## Checks for implementation

- Verify UUID version, concurrent number allocation, leading-zero preservation and replay of creation requests.
- Reject a payment of ₹10.001 before insertion. Reproduce the [interest example](../../04-modules/12-finance/README.md#fr-fin-01) with the selected storage precision.
- Verify that an instant at 18:30 UTC starts the next business date in Asia/Kolkata. Preserve an explicitly assigned posting date on delayed processing.
- Confirm that unsupported fixed statuses fail at the database boundary and concurrent edits cannot both update the same version.
