# REST API standard

Discussion 31 · Accepted for design across the [service boundaries](decisions/0002-service-communication.md). Examples describe planned APIs. Individual operations remain with their [owning modules](../04-modules/README.md).

## HTTP boundary

Use the portal BFF prefix `/api/v1` and private service prefix `/internal/v1`. Keep private interfaces off portal routes. Use plural kebab-case resources, HTTP methods for ordinary operations and explicit commands for domain actions. Keep the [support route](../04-modules/shared-contracts/service-notification.md) at `/api/v1/tickets`.

| Operation | Example | Success |
|---|---|---|
| Read | GET /api/v1/accounts/{id} | 200 with the authorized representation |
| Create | POST /api/v1/tickets | 201 with the ticket and Location |
| Submit | POST /api/v1/transfers | 201 for a created transfer or 202 with a status reference for pending processing |
| Command | POST /api/v1/transfers/{id}/cancel | 200 with current state or 409 if already dispatched |
| Callback | POST /internal/v1/callbacks/payments | 204 after durable receipt, including verified duplicates |

Use portal sessions and CSRF controls for browser mutations. Use Keycloak OAuth2 client credentials on machine calls. Preserve delegated user context and check scope in the receiving service. Apply additional [payment integrity checks](../04-modules/shared-contracts/payment.md). Propagate a correlation ID and OpenTelemetry context across HTTP and [Kafka](kafka-standard.md).

Use Spring HTTP Service Interfaces backed by RestClient for synchronous operations. Keep remote calls outside local transactions and ledger locks. Coordinate cross-service changes through sagas with persisted references, inquiry and explicit recovery. Apply Resilience4j selectively. Never blindly retry an uncertain payment submission.

## Representation

Use camelCase JSON, Java records for DTOs where suitable, and UUID v7 resource IDs. Keep display numbers and leading zeros as strings. Use ISO 8601 UTC instants for events and date-only values for Asia/Kolkata business dates. Represent posted money as decimal strings with currency. Validate precision before converting to BigDecimal under [ADR 0006](decisions/0006-database-conventions.md).

Return individual resources directly. A typical account response is shown below.

```json
{
  "accountId": "0195c428-3b70-7000-8000-000000000001",
  "accountNumber": "XXXXXX1234",
  "accountType": "SAVINGS",
  "availableBalance": { "amount": "25000.00", "currency": "INR" },
  "status": "ACTIVE"
}
```

Use [offset pagination](decisions/0007-jpa-and-repositories.md) for administrative lists. Start at page zero, default to 20 items and accept sizes 1–100. Return an empty collection as a successful response.

```json
{ "content": [], "page": 0, "size": 20, "totalElements": 0, "totalPages": 0 }
```

For transactions, large ledgers, audit and notification history use an opaque cursor carrying the sort value and unique tie-breaker. Return `content` and `nextCursor`, with null at the end. Recheck authorization on every page. Reject unsupported sorts and cursors incompatible with the requested filters. Keep export limits separate.

## Failures

The implemented foundation accepts one UUID in `X-Correlation-ID`, replaces absent, malformed or repeated values and returns the ID in the response header and problem body. Generic failures use `API_` followed by the HTTP status name, for example `API_BAD_REQUEST`. The instance is a UUID URN to avoid echoing request data. Domain codes below are planned.

Use RFC 9457 Problem Details with Spring `ProblemDetail`, centralized `@RestControllerAdvice` and `application/problem+json`. Provide a stable module code for client behavior. Use prefixes such as ACC, TRF, IAM, RSK and FIN. Exclude stack traces, internal queries, raw submitted secrets and confidential risk signals.

```json
{
  "type": "/problems/insufficient-funds",
  "title": "Insufficient funds",
  "status": 422,
  "detail": "The available balance is insufficient.",
  "code": "TRF_INSUFFICIENT_FUNDS",
  "correlationId": "a38c40c1-9127-4e39-82ee-9496882bd435"
}
```

| Status | Meaning |
|---|---|
| 400 | Malformed or invalid input, missing required key or unsupported precision |
| 401 / 403 | Authentication required / authenticated caller lacks permission |
| 404 | Resource missing or deliberately hidden by access policy |
| 409 | Conflicting payload, stale version or incompatible state |
| 422 | Well-formed instruction violates a business rule |
| 429 | Request limit exceeded |
| 500 / 503 | Unexpected error / dependency unavailable |

## Idempotency and concurrency

Require `Idempotency-Key` on financial instructions, account creation, onboarding, approvals, payment processing, reversals, manual batch triggers, ticket creation and other commands marked idempotent in their module. Use the provider event ID for incoming callbacks as specified by the payment contract.

1. Authenticate, authorize and validate. Scope a PostgreSQL unique key to realm, actor, operation and supplied key. Fingerprint the target and normalized business input. Exclude transport metadata such as trace IDs.
2. Atomically claim the key before effects. Store the fingerprint, operation reference, status, result reference and expiry. A concurrent identical request reads the existing outcome or receives 202 and the pending reference. Conflicting content returns 409.
3. Commit the business change, result reference and outbox event together. Recover multi-step work by reference. On replay, check authorization again and return the existing result or current status without repeating side effects.
4. Keep ordinary completed keys for 24 hours initially. Never expire unresolved work. Preserve financial operation identities and unique posting purposes permanently, including the mapping needed to recognize late financial retries after response cleanup. A correlation ID is for tracing only.
5. Use JPA `@Version` for mutable resources and targeted locks for shared balances, holds and limits. Recheck eligibility under lock. Follow the [ledger rules](../04-modules/06-ledger-treasury/design.md).

## Contract checks

Document each operation in OpenAPI with authorization, accepted fields, headers, response examples, status codes, replay semantics, callbacks and SSE where applicable. Publish Swagger UI for authorized exploration. Keep compatible additions in v1 and introduce a new major path for incompatible changes.

- Use MockMvc for response shapes, errors, access denial, page bounds, cursor ties and unsupported precision.
- Use Spring Boot Test with PostgreSQL Testcontainers to race key claims and versioned edits. Verify one posting after timeout, restart and ordinary key cleanup. Reject conflicting payloads.
- Use WireMock for unavailable dependencies and lost acknowledgements. Verify inquiry instead of resubmission. Use ArchUnit to check module boundaries and prevent controllers exposing persistence entities.
