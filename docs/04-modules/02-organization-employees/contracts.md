# Organization interfaces, screens and tests

Discussion 21 · Proposed contracts for [Core Banking organization workflows](README.md). Paths use the Employee Portal BFF under `/api/v1`. Apply the [authorization matrix](../../02-requirements/authorization-matrix.md) to every request. The customer-facing branch directory exposes only public retail details.

## HTTP operations

| Method and path | Caller and input | Outcome |
|---|---|---|
| GET /branches | Authorized staff, status and location filters | Scoped paged directory |
| GET /branches/{id} | Authorized staff | Branch details, manager and status |
| POST /branches | OM, retail name and address | Draft with generated branch code |
| PATCH /branches/{id} | OM, editable details and version | Updated directory entry |
| POST /branches/{id}/status-transitions | OM, target status, version and reason | Validated activation, suspension or reopening from suspension |
| POST /branches/{id}/closure-requests | Assigned BM, reason | OM approval request with closure checks |
| POST /branches/{id}/manager-appointments | OM, incoming manager ID and expected current appointment | Initial appointment or atomic replacement |
| GET /employees | OM or scoped BM, branch, status, role and search filters | Paged staff directory |
| GET /employees/{id} | Authorized manager | Permitted profile, assignment and access status |
| POST /employee-creation-requests | BM, own branch, officer or teller details | OM approval request |
| POST /employees | OM, role, unit, contact and employment details | Employee pending activation or independent approval request for another OM |
| PATCH /employees/{id} | Authorized manager, permitted profile fields and version | Updated profile. Reject role, number and assignment changes. |
| POST /employees/{id}/status-transitions | Authorized manager, target status, reason and version | Record lifecycle decision and revoke access when required |
| POST /employees/{id}/transfers | Source BM, source assignment, destination branch and reason | Sequential approval request |
| GET /employee-transfers/{id} | Participating managers and OM | Decision history, current stage and execution result |
| GET /employees/{id}/assignments | Authorized manager | Current and historical assignments |

Use the common approval service for checker decisions and [identity endpoints](../01-identity-access/contracts.md) for invitation reissue and MFA recovery. Retain the original request reference on a retry. Mutations accept an idempotency key. Return 201 for creation, 202 for pending approval, 200 for completed updates, 403 for denied actions and 409 for stale versions, conflicting appointments or blocked transitions. Include a safe error code and correlation ID.

## Transfer example

```mermaid
sequenceDiagram
    actor Source as Source BM
    participant Core as Core Banking
    actor Destination as Destination BM
    actor Ops as Operations Manager
    Source->>Core: Request transfer with current assignment ID
    Destination->>Core: Approve incoming employee
    Note over Core: Original assignment remains effective
    Ops->>Core: Approve final stage
    Core->>Core: Revalidate and switch assignment atomically
    Core->>Core: Enforce new scope and invalidate prior access
    Core-->>Source: Execution result
```

If revalidation fails, preserve approval history, report failed execution and keep the original assignment. An external notification failure cannot reverse a completed assignment.

## Kafka events

Publish committed changes through the [transactional outbox](../../03-architecture/decisions/0002-service-communication.md#business-events). Include event ID, type, version, UTC time, correlation ID and relevant opaque resource references. Avoid contact details, photos, credentials and invitation links.

| Event | Consumer action |
|---|---|
| `branch.status.changed` | Invalidate branch directory caches. Customer Service refreshes branch availability. |
| `branch.manager.replaced` | Notify affected managers and refresh work queue ownership. |
| `employee.created` | Track successful provisioning initiation. Identity provisioning owns the invitation. |
| `employee.transferred` | Notify affected staff and managers using the transfer and branch references. |
| `employee.access.changed` | Reuse the identity event for access notices. Enforce restrictions in Core independently of Kafka delivery. |

## Portal screens and acceptance scenarios

| Requirement | Screen | Verification |
|---|---|---|
| FR-ORG-01 | OM branch directory, setup and manager appointment | Block activation without a ready BM. Race two appointments and verify one winner. Fail a replacement halfway and verify the original appointment survives. |
| FR-ORG-01 | Employee list, creation form, profile and activation timeline | A BM may request only officers and tellers for their branch. Replayed approval produces one employee. Reject a role edit and retain the original employee number. |
| FR-ORG-01 | Employee status action and confirmation | Two concurrent deactivation requests with three active OMs must leave at least two active. A suspended employee loses access. |
| FR-ORG-02 | Branch closure checklist | Show unresolved accounts, home branch references, personnel and cash obligations. Block closure until resolved. Preserve closed branch history. |
| FR-ORG-03 | Transfer form, incoming queue, OM decision and assignment history | Destination approval alone leaves the assignment unchanged. Final approval changes the branch once, preserves role and rejects the old session. |
| FR-ORG-03 | Transfer execution result | Cover rejection, expiry, stale assignment and an open teller session. None may partially move the employee. |

Use PostgreSQL integration tests for invariants, MockMvc for scoped endpoints, Vitest for form and queue states and Playwright for the multi-manager journey. Validate event replay with the notification consumer.

## US03-02 implementation

[Core organization](../../../backend/core-banking-service/src/main/java/tech/harishr/nexusbank/core/organization/) serves the employee BFF under `/api/v1/branches`. The [employee screen](../../../frontend/projects/employee-portal/src/app/branches.html) provides OM administration and a BM view of the current assignment. The customer-facing directory is outside this staff workflow.

- List with zero-based `page`, exact `status` and case-insensitive `city` (20 rows). Details include the status timeline. Redis keys include database revision, environment and branch scope. Committed branch changes rotate the revision. Pages expire after 60 seconds. Set `BRANCH_CACHE_ENV` per environment when sharing Redis.
- Create with `name`, `address`, `city`, `state` and `postalCode`. PATCH sends these fields plus `version`. Head office reserves 0000. Retail codes start at 0001 with simulated IFSC prefix NEXU000. The eligible-managers endpoint lists active unassigned BMs. Appointments require `employeeId`, `expectedAppointment` (null initially), version and reason. The assignment trigger maintains the E02 employee branch field and invalidates access on change.
- Under `/{id}`, POST `status-transitions` with target, version and reason. A BM posts `closure-requests` with version and reason. An OM posts `approve` or `reject` with the requestId, version and reason. Approval requires the same manager appointment. A stale request can be rejected. GET `closure-checklist` shows decisions and blockers. POST `close` with version and reason ends handover and closes atomically. Reload on a version conflict.
- Staff are checked directly. Future producers must register open accounts, customer home references, cash sessions, nonzero vault balances and pending work in `organization.branch_obligations` using their own reference IDs and set `resolved_at` on release. V010 serializes new obligations against closure. Customer Service must use a service contract for this integration and retain ownership of customer data. An empty register cannot establish that an unconnected system is clear. Kafka events and the shared approval workflow are pending.

## US03-03 staff appointments

The [employee dashboard](../../../frontend/projects/employee-portal/src/app/staffing.ts) uses the employee-only BFF under `/api/v1/staff`. [Core staffing](../../../backend/core-banking-service/src/main/java/tech/harishr/nexusbank/core/staffing/) derives actor and scope from the validated employee identity. The current implementation groups the proposed creation endpoints under one resource.

| Endpoint | Rule |
|---|---|
| GET or POST /requests | BM submission is scoped to the current assignment and limited to BO or TELLER. OMs directly appoint BMs, risk analysts and auditors. An additional OM needs independent review. |
| POST /approvals/{id} | OM decision under a row lock. Reject with a reason. Approval rechecks the current branch appointment, records one employee and exchanges pending work for a staffing obligation. |
| POST /requests/{id}/retry | OM only. Retry an approved appointment with no identity. The original approval reference also identifies the invitation. |
| GET /employees | OM bank-wide or assigned BM within branch. |
| POST /employees/{id}/status | OM only, with version, reason and target. No self-deactivation. Preserve two active OMs and an assigned manager during operation and handover. |

The employee number retains the E02 generated NB format. Role and assignment changes are excluded from the status payload. A failed post-commit invitation leaves a recoverable approved appointment. Suspension and departure invalidate local access and sessions through the identity triggers. Provider-wide logout and security notification evidence remain in the E02 acceptance work. The shared workflow inbox and expiry rules follow in US03-05 through US03-07.

## US03-04 employee transfers

With US03-05, use the [approval inbox](../08-approvals/README.md#employee-review-inbox) for both checker stages. The transfer decision route accepts only source cancellation and OM override proposals.

The [employee screen](../../../frontend/projects/employee-portal/src/app/transfers.html) uses the staff BFF under `/api/v1/staff`. The current local endpoints group the proposed operations as follows.

- GET `destinations` lists other active retail branches with active manager identities. POST `employees/{id}/transfers` accepts the current assignment ID, destination ID and reason. [Core](../../../backend/core-banking-service/src/main/java/tech/harishr/nexusbank/core/staffing/Transfers.java) derives the source from the BM session. Only active officers and tellers qualify. A source may hand over staff while closing.
- GET `transfers` and `transfers/{id}` show scoped requests and their decision history. POST `transfers/{id}/decision` accepts a version, CANCEL or OVERRIDE and a required reason. Requests use the three-day employee deadline. Expired requests become non-actionable on read and are retired when resubmitting. See [corrections and deadlines](../08-approvals/README.md#corrections-and-deadlines) for timer processing and transfer revisions.
- The destination BM accepts or declines. Acceptance leaves the employee at the source pending OM approval. An OM may propose an override of a destination rejection only. The original rejection remains linked and a different OM decides the proposal. The source BM may cancel a pending transfer. A new submission supersedes an earlier declined request.
- [Final approval](../../../backend/core-banking-service/src/main/java/tech/harishr/nexusbank/core/staffing/TransferDecisions.java) checks both appointments and revalidates the current employee, assignment, destination and unresolved duties. A business blocker records FAILED and leaves the original assignment in place. For unchanged instructions an independent OM can [retry the confirmed failure](../08-approvals/README.md#execution-and-retry) after resolving the cause. New instructions need a new review. A database error rolls back the transaction. Success records both assignment boundaries at the same instant, invokes E02 access invalidation and stores one unpublished employee.transferred event. Kafka publication follows in E04.
- Duty owners must populate `organization.branch_obligations.assignment_id` when opening employee work. Until cash integration supplies that reference, an unassigned open CASH_SESSION blocks any teller departure from its branch. Cash session creation and resolution remain future teller functionality.

For later verification, prepare two active branches with different signed-in managers, an active teller and two OMs. Submit from the source, accept at the destination and verify no assignment change until OM approval. Confirm that the prior session fails and a fresh login uses the new scope. Repeat with a rejected destination, two independent OMs and a justified override. See [transfer scenarios](../../../backend/core-banking-service/src/test/java/tech/harishr/nexusbank/core/staffing/TransferTests.java).
