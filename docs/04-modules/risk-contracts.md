# Risk and dispute interfaces

Discussion 27 · Proposed contracts and acceptance checks for [risk decisions and investigations](risk-design.md). Use the portal BFF prefix `/api/v1`. Check employee permission, assignment, branch scope and customer ownership on every request.

## Employee Portal

| Screen | Method and path | Behavior |
|---|---|---|
| Risk dashboard and alert queue | GET /risk/summary, GET /risk/alerts | Analysts and Operations Managers (OMs) filter by severity, status, assignee and age. Show overdue cases and held instructions. |
| Investigation workspace | GET /risk/cases/{id}, POST /risk/cases/{id}/assignment | Return relevant account activity and score breakdown. Analyst may claim an unassigned case. OM may assign or reassign. |
| Evidence and notes | POST /risk/cases/{id}/entries | Append a note or protected evidence reference with actor and timestamp. Audit access to evidence. |
| Held transactions | POST /risk/cases/{id}/decisions | Analyst submits clearance, confirmed fraud or escalation with reason and expected version. Return the current instruction state. |
| Protective freezes | POST /risk/cases/{id}/freezes, POST /risk/freezes/{id}/changes | Analyst supplies account, reason and expiry. Route extension or early release through OM approval. |
| Policy and assessment simulator | GET /risk/policies, POST /risk/policies, POST /risk/preview | OM proposes a policy for independent approval. Authorized analysts and OMs preview a version and see each signal, contribution, total and action. |
| Dispute queue | GET /disputes, GET /disputes/{id}, POST /disputes/{id}/decisions | Assigned staff review evidence, request information, reject or propose resolution. Return any required approval reference. |

Use an idempotency key for commands. On a stale assignment or decision return HTTP 409 and reload current state. Never accept a caller-supplied score as authorization. A preview cannot create live assessments, alerts, holds, tasks, notifications or postings.

## Customer Portal and service boundaries

| Screen | Method and path | Behavior |
|---|---|---|
| Completed transaction | POST /tickets | Submit a dispute with transaction reference, category, explanation and optional evidence. Authorized staff can file on behalf of a customer. |
| My disputes | GET /tickets, GET /tickets/{id} | Filter by dispute type. Return public timeline, information requests and customer-safe outcome. |
| Reply and upload | POST /tickets/{id}/messages | Submit text and permitted attachment references for the ticket. |
| Closed dispute | POST /tickets/{id}/reopen | Supply new evidence. Retain original ticket and dispute references. |

Customer Service sends the ticket ID, verified actor context, customer, transaction and category to Core via `POST /internal/v1/disputes`. Core validates eligibility and returns the dispute reference and state. On timeout, retrieve by ticket ID before repeating the same operation. Route reopening through Core's active-dispute check. Return a conflict for a different ticket on an already disputed transaction. Keep any pending ticket visibly unconfirmed until Core responds.

Core exposes the public outcome by ticket ID for Customer Service. Keep analyst notes, rule weights, internal evidence and score explanations out of customer responses. A ticket status change cannot execute a correction.

Follow [ADR 0002](../03-architecture/decisions/0002-service-communication.md). Publish `fraud.alert.created` through the Core outbox with event ID, alert reference, severity, timestamp and correlation ID. Notification Service targets authorized employees and deduplicates deliveries. Use `approval.requested` for independent decisions. Refresh authorized queues through SSE. Send customers only the action required or the public outcome.

## Verification scenarios

| Requirement | Expected result |
|---|---|
| FR-RSK-01 | With no other signals, ₹1,20,000 to a new registered internal beneficiary from an unknown device scores 30 + 20 + 15 = 65. Preview changes no operational state. Live submission holds once. |
| FR-RSK-01 | Exercise 29/30, 59/60, 79/80 and the cap at 100. Four prior samples skip the pattern rule. Five allow comparison. Exactly three times the mean contributes zero. Three ₹50,000 cash movements within 24 hours trigger the cash rule once. |
| FR-RSK-01 | A valid transaction-specific verification satisfies medium risk. Changing the instruction invalidates it. A flagged scheduled occurrence requires fresh verification. |
| FR-RSK-02 | Race two analysts claiming a case. Only one succeeds. Clearing the ₹1,20,000 example still requires source branch manager approval. A blocked instruction cannot resume. |
| FR-RSK-02 | Race expiry and clearance, including restart after 24 hours. Release an expired unsubmitted reservation once. Retain an uncertain external hold. A post-settlement alert leaves the journal unchanged. |
| FR-RSK-03 | Reject an unjustified freeze and unapproved extension. Expire the protective freeze with a customer freeze active. Debits remain blocked. |
| FR-RSK-04 | Reject incomplete transactions and filings beyond 90 days. Race staff and customer filings. Create one active dispute. Verify each category's queue and prevent another customer from viewing the ticket or evidence. |
| FR-RSK-04 | No credit before approved execution. Failed corrections stay unresolved. Reopen with new evidence and retain the previous outcome. Replayed decisions cannot create a second refund. |
