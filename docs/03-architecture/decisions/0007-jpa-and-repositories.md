# ADR 0007 — JPA relationships and repository design

**Accepted for design · Discussion 19.3.** Apply these conventions to application-owned persistence code. Follow the [aggregate boundaries](0004-domain-modelling.md), [database ownership rules](0005-database-ownership.md) and [storage conventions](0006-database-conventions.md).

## Relationships and lifecycle

| Boundary | Mapping | Example |
|---|---|---|
| Inside an aggregate | Map owned associations explicitly. Fetch lazily by default. | A journal entry owns its lines. Persist them together and preserve posted lines. |
| Independent aggregates or modules | Store the referenced ID. Enforce a local foreign key where appropriate. | An account stores a branch UUID. Branch information comes from the organization module's public interface. |
| Separate services | Use stable IDs and authorized API or projection data. | An account holds the customer UUID issued by Customer Service. |
| Relationship with its own history | Use an explicit association entity instead of direct many-to-many mapping. | Investigation assignments retain who assigned an analyst and when the assignment ended. |

Cascade persist only for owned children. Opt into merge, refresh or detach when required. Avoid blanket cascading. Limit orphan removal to disposable, exclusively owned children. Closing an account must preserve transactions and statements. Use domain status transitions, notification dismissal and expiry of temporary data instead of a universal deletion flag.

Use protected no-argument constructors, selective Lombok getters and business methods for changes. Avoid generated setters and Lombok `@Data` on entities. Define stable equality and hash codes, and exclude lazy relationships from string output. Keep repositories internal to their feature and return DTOs from controllers.

## Query selection

Keep Open Session in View disabled. Load required data and map results within the service boundary. Choose a fetch plan for the use case.

| Need | Approach |
|---|---|
| Simple lookup and update | Spring Data JPA derived queries or JPQL |
| Required associations | Targeted fetch joins, entity graphs or batch fetching within the aggregate |
| Search and lists | JPA Specifications for dynamic filters, DTO or interface projections for selected columns |
| Financial reporting | Spring JdbcClient or native SQL over authorized data owned by the service |
| High-volume writes | JDBC batching and bounded Spring Batch chunks where appropriate |

For a paged list with child collections, page root IDs first and fetch the required details in bulk, preserving root order. For employee listings, resolve distinct branch IDs in one bulk request to the owning module. Avoid a branch lookup per row. Defer additional query frameworks.

## Pagination and transactions

Use offset pagination for customer, employee, branch and initial approval lists. Use cursor pagination for transaction history, audit logs and large ledger histories. Allowlist sort fields, add a unique tie-breaker and include both values in the cursor. Default to 20 records and cap interactive pages at 100. Handle large exports separately.

Application services own transaction boundaries. Use read-only transactions for suitable queries and atomic write transactions for postings. Keep remote calls outside database transactions and record outgoing events through the transactional outbox. A batch chunk cannot split a balanced posting.

## Verification

- Compare query counts for a small and a full page. Fail if queries grow by one per row. Verify response serialization with the persistence context closed.
- Page through equal timestamps using the unique tie-breaker. Check for missing or repeated rows on a fixed dataset. Reject unsupported sort fields and enforce the page cap.
- Close an account and verify that journal lines and statements remain available. Roll back a failed posting and check both ledger legs and its outbox record.
