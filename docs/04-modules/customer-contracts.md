# Customer management interfaces and tests

Discussion 23 · Proposed contracts for the [customer lifecycle](customer-management.md). Paths use the portal BFF prefix `/api/v1`. Scope self-service operations to the authenticated owner. Employee actions require current role, branch and case permissions. Keep protected data out of general-purpose responses.

## HTTP operations

| Method and path | Input and outcome |
|---|---|
| GET /me/customer-profile | Return own masked profile, status, home branch and editable fields. |
| PATCH /me/customer-profile | Accept direct changes to photo reference, occupation and income range with expected version. Reject protected fields. |
| POST /me/contact-changes | Start verification for one proposed email or mobile. Return an opaque verification reference. |
| POST /me/contact-changes/{id}/verify | Verify the pending change, enforce uniqueness and coordinate any login email update with Keycloak. |
| POST /me/profile-corrections | Submit address or identity changes with evidence references. Return a service request ID. |
| POST /me/home-branch-transfers | Request a destination retail branch. Return the ticket for sequential review. |
| POST /customers/{id}/status-requests | Submit a scoped restriction, block or clearance request with reason and expected state for independent review. |
| POST /me/relationship-closures | Start closure checks and return the service request ID. |
| GET /customers/{id}/status-history | Return authorized history for a specific case with pagination and masking. |

Use the shared approval interface for decisions. Return 202 for pending actions, 403 for denied operations, 409 for stale versions or conflicting requests and 422 for ineligible changes. Reuse the original result on identical retries. Never disclose another customer's details in duplicate errors.

## Ownership and synchronization

Customer Service commits the state, history, business audit and outbox event together. Core Banking consumes versioned changes for its local reference data. Ignore replayed and older versions. Reconcile missing versions with Customer Service. Use authoritative eligibility checks before a sensitive operation if the local view may be stale.

| Producer | Event | Effect |
|---|---|---|
| Customer Service | `customer.profile.updated` | Refresh the minimum required customer reference fields |
| Customer Service | `customer.status.changed` | Refresh restrictions and issue mandatory notices |
| Customer Service | `customer.home-branch.changed` | Refresh routing for customer-level requests without transferring accounts |
| Customer Service | `customer.digital-access.changed` | Reuse the identity contract for revocation notices |

Proposed internal calls use machine authorization. Core queries Customer Service for operation-specific eligibility. Customer Service queries Core for outstanding obligations and closure blockers. Coordinate a closure in progress with Core to prevent concurrent account creation or new obligations between the final check and closure. Test the race before enabling closure.

## Screens and acceptance scenarios

| Screen | Scenario and expected result |
|---|---|
| Customer profile and contact verification | Concurrent claims for an email yield one winner. A failed update leaves the original contact usable. Verify that neither user can change their customer number. |
| Address and KYC correction form | Verify evidence, approval level and masked revision history. Rejection preserves original values. |
| Home branch request and manager queue | The source decision alone changes nothing. Final approval updates routing and history once. Account branches stay unchanged. |
| Employee status review | A restricted customer may receive eligible credits but cannot withdraw. A blocked customer cannot initiate or receive customer payments and can still raise a dispute. |
| Account and relationship closure requests | Closing the final account leaves profile access intact. A pending dispute or unverifiable obligation prevents relationship closure. A completed closure denies further customer access. |
| Processor and employee integration tests | Deliver a stale active event after a block. Confirm no access is restored and an independent account freeze survives customer clearance. |

Use JUnit for lifecycle rules, MockMvc for permissions, PostgreSQL Testcontainers for conflicting writes, WireMock for unavailable services and Playwright for the two-manager transfer journey.
