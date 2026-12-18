# Onboarding interfaces, screens and verification

Discussion 22 · Proposed HTTP and Kafka contracts for [onboarding](03-onb.md). These are design inputs for OpenAPI and AsyncAPI. Implementation and integration tests are pending.

## Portal operations

Paths are relative to `/api/v1`. In this table `{id}` is the application UUID. Scope every operation to the applicant or authorized staff. Require the expected revision or version for changes, and an idempotency key for submissions and actions with external effects.

| Method and path | Caller and input | Result |
|---|---|---|
| POST /applications | Verified applicant or assisted-entry officer, channel | Create a draft or return the current one on replay |
| GET /applications | Applicant history or authorized branch queue, filters and page | Scoped results with reference, status and next action |
| GET /applications/{id} | Owner or authorized staff | Masked summary, revisions, status history and permitted remarks |
| PATCH /applications/{id} | Applicant or assisting officer, draft fields and version | Autosaved draft with updated version |
| POST /applications/{id}/documents | Authorized editor, document type and synthetic file | New document reference and version |
| GET /applications/{id}/documents/{documentId} | Authorized viewer | Audited retrieval of the selected private file |
| POST /applications/{id}/submit | Authorized editor, revision and chosen evidence | Validate eligibility and submit or resubmit to the branch queue |
| POST /applications/{id}/assignments | BO claims an unassigned case or BM assigns an officer with reason | Current assignment and version |
| POST /applications/{id}/documents/{documentId}/verifications | Assigned BO, revision, decision and reason | Append verification outcome |
| POST /applications/{id}/corrections | Assigned BO or authorized checker, revision, fields and remarks | Return to applicant or assisted editor |
| POST /applications/{id}/approval-requests | Assigned BO, verified revision | Submit the immutable revision to the Core approval workflow |
| GET /applications/{id}/execution | Owner or authorized staff | Completion status. Internal failure details remain staff-only. |

Route the BM's decision through the common approval interface. Customer Service must verify the decision, approved revision and application branch before acting. Use 201 for creation, 200 for reads and updates, 202 for asynchronous requests, 403 for denied operations, 409 for stale or conflicting requests and 422 for invalid submissions. Return safe error codes with a correlation ID. Avoid exposing another customer's details on duplicate detection.

## Internal account creation contract

Customer Service calls Core Banking with a service identity. Proposed `POST /internal/v1/first-accounts` carries the application reference as the idempotency key and supplies the approved revision, approval reference, customer UUID, branch UUID, product and optional nominee. Core verifies approval and branch eligibility. Respond with the original account UUID on identical replay and reject conflicting payloads.

After a timeout, query `GET /internal/v1/first-accounts/{applicationReference}`. Complete only on confirmed success. Leave unknown outcomes pending and reconcile. A confirmed absence allows a same-key retry. A confirmed failure requires resolution. Never use a customer-created event as another account creation command.

## Event contracts

Publish through each owner's transactional outbox. Carry event ID, schema version, UTC time, correlation ID and opaque references. Keep uploaded files, identity numbers, personal form data and internal review remarks out of notification events.

| Producer | Event | Consumer behavior |
|---|---|---|
| Customer Service | `onboarding.application.submitted` | Notify the branch queue of the current revision |
| Customer Service | `onboarding.correction.requested`, `onboarding.application.rejected` | Notify the applicant or assisting officer to review the case |
| Core Banking | `onboarding.approval.decided` | Customer Service verifies the decision and processes the approved revision once |
| Core Banking | `account.created` | Correlate the first account with onboarding. Suppress a duplicate welcome notice. |
| Customer Service | `customer.created` | Core updates its customer reference after confirmation |
| Customer Service | `customer.onboarding.completed` | Notification Service sends one welcome notice per intended channel |

## Screens and acceptance scenarios

| Requirement | Portal screen | Test outcome |
|---|---|---|
| FR-ONB-01 | Registration and assisted-entry wizard | Display the synthetic-data warning. Accept an Indian resident on their 18th birthday and reject a submission one day earlier. Reject non-residents. |
| FR-ONB-01 | Draft and application history | Resume saved progress. Concurrent attempts leave one active application. Expire only an abandoned draft after 30 days. Reapplication after rejection retains prior reasons. |
| FR-ONB-02 | Evidence upload and verification | Reject invalid file type, size or missing evidence. Replace one rejected file and verify the old version remains attached to the original revision. |
| FR-ONB-02 | Branch queue and review workspace | Two officers claim one case. Only one wins. After reassignment the previous officer cannot submit a decision. |
| FR-ONB-02 | Correction and resubmission | Repeat correction twice. Preserve versions and prevent approval of stale evidence. Concurrent duplicate PAN submissions cannot create two customers. |
| FR-ONB-03 | Manager approval inbox | Reject a decision from a wrong branch or maker. A rejected application creates no account. |
| FR-ONB-03 | Completion and reconciliation view | Simulate a lost response after account creation. Restart, reconcile and replay events. Verify one customer, one account, one completion and one welcome notice per channel. |
| FR-ONB-03 | Assisted activation choice | Declining digital access leaves the approved account usable at the branch without a login. |

Use JUnit for eligibility and transitions, PostgreSQL Testcontainers for competing writes, MockMvc for scope checks, WireMock for ambiguous responses and Playwright for portal handoffs. Verify Kafka redelivery with the notification consumer.
