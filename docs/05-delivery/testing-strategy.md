# Testing strategy

Follow the [quality targets and execution plan](../02-requirements/non-functional-requirements.md#test-execution-plan). Introduce tests alongside each feature. The table describes the intended suite as implementation progresses. Check the [current pipeline](../../infrastructure/ci.groovy) before claiming automated coverage.

| Frequency | Tools and scope | Evidence |
|---|---|---|
| Every build | JUnit, Mockito, AssertJ, MockMvc and ArchUnit for business rules, roles, API errors and dependencies | Named positive and negative cases, formatting, static checks and security scan results |
| Every build | Spring Boot with disposable PostgreSQL and targeted Testcontainers tests | Migration, transaction, locking, idempotency, audit and rollback evidence |
| Every build | Vitest, Angular Testing Library, HTTP testing utilities and production builds | Both portals, loading and recovery states, permission visibility, bundle budgets and coverage |
| On demand or dedicated pipeline | Kafka and Redis Testcontainers, WireMock and Awaitility | Repeated messages, delayed callbacks, cache loss, session revocation and convergence with bounded waits |
| On demand | Playwright, axe-core, keyboard checks and separate user contexts | [Browser journeys](../03-architecture/frontend-verification.md), including maker-checker and cross-customer denial |
| On demand and before the portfolio release | k6, optional metrics and traces, controlled dependency stops | [Capacity and recovery results](../03-architecture/technology-validation.md) including peak resource use |

## Regression scenarios

1. Submit an application, correct it, verify it as an officer and approve as a different manager. Lose the first account response and recover one account.
2. Post a teller deposit. Race two debits that cannot both be funded. Verify the original ledger, available balance, holds and audit after commit or rollback.
3. Simulate payment timeout, duplicate confirmation and delayed settlement. Check one posting per purpose. Restart consumers and verify no duplicate notifications.
4. Clear a risk hold and confirm outstanding manager approval still applies. Deny sensitive evidence to an unrelated actor.
5. Restart month-end after a committed chunk and compare statement balances, interest, charges and reconciliation with a clean run.

Record the requirement ID, test revision, environment, fixture size, actions, expected result, observed result and evidence. Run heavy suites separately on the 8 GB PC. Publish JaCoCo and Vitest coverage against [progressive targets](../02-requirements/non-functional-requirements.md#progressive-line-coverage-targets). Coverage thresholds remain advisory initially. A failed financial or authorization check requires investigation regardless of coverage.
