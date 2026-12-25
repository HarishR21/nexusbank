# NexusBank Taiga backlog

**15 epics · 85 user stories · 255 tasks** covering the [implementation roadmap](implementation-roadmap.md) and all [48 functional requirements](../02-requirements/requirements-traceability.md).

## Entering the backlog

1. Create an epic from a numbered heading and its one-line description. Each epic matches one phase. Use the release in the table as a milestone label.
2. Create each numbered user story under its epic. Copy the heading as the subject and the “As a” sentence as the description. Keep the IDs for cross-referencing. For example, US00-01 corresponds to P0-01 in the roadmap.
3. Create each bullet as a separate task under that story. The links lead to the detailed design or acceptance scenarios. Use the [definition of done](definition-of-done.md) for common testing, security and documentation checks.

Start with E00 and add later epics as needed. Track progress, estimates and assignees in Taiga. These are proposed work items, with no completion status implied.

| Epic | Target | Stories | Tasks |
|---|---|---:|---:|
| [E00 Engineering foundation](#e00-engineering-foundation) | v0.1.0 | 6 | 18 |
| [E01 Portal foundation](#e01-portal-foundation) | v0.1.0 | 4 | 12 |
| [E02 Identity and access](#e02-identity-and-access) | v0.2.0 | 6 | 18 |
| [E03 Organization and approvals](#e03-organization-and-approvals) | v0.2.0 | 7 | 21 |
| [E04 Messaging and notifications](#e04-messaging-and-notifications) | v0.3.0 | 6 | 18 |
| [E05 Ledger and account foundation](#e05-ledger-and-account-foundation) | v0.4.0 | 5 | 15 |
| [E06 Onboarding and customer accounts](#e06-onboarding-and-customer-accounts) | v0.4.0 | 10 | 30 |
| [E07 Branch cash operations](#e07-branch-cash-operations) | v0.5.0 | 5 | 15 |
| [E08 Internal transfers](#e08-internal-transfers) | v0.6.0 | 5 | 15 |
| [E09 External payments](#e09-external-payments) | v0.7.0 | 4 | 12 |
| [E10 Fraud and disputes](#e10-fraud-and-disputes) | v0.8.0 | 5 | 15 |
| [E11 Interest, charges and financial jobs](#e11-interest-charges-and-financial-jobs) | v0.8.0 | 5 | 15 |
| [E12 Customer support and announcements](#e12-customer-support-and-announcements) | v0.9.0 | 6 | 18 |
| [E13 Reporting and audit](#e13-reporting-and-audit) | v0.9.0 | 6 | 18 |
| [E14 Portfolio release](#e14-portfolio-release) | v1.0.0 | 5 | 15 |

## E00 Engineering foundation

Make the five Spring Boot applications independently buildable and runnable on the local machine.

[Phase reference](technology-validation-checklist.md) · v0.1.0

### US00-01 Establish the build baseline

As a developer, I want a verified starting point so I can detect regressions during restructuring.

[Design reference](implementation-roadmap.md#phase-0-engineering-foundation)

- Record Java, Maven, Node, npm and Docker availability
- Run the existing backend and portal checks
- Capture startup commands, results and blocked checks

### US00-02 Introduce the Maven parent

As a developer, I want one parent build so I can manage shared versions across services.

[Design reference](../03-architecture/decisions/0003-backend-structure.md)

- Move the existing backend into Core Banking
- Configure parent dependency and plugin management
- Update Docker build paths and verify the health endpoint

### US00-03 Create service skeletons

As a developer, I want separate application builds so I can change one service independently.

[Design reference](../03-architecture/decisions/0001-service-boundaries.md)

- Add Gateway, Customer Service, Notification Service and Payment Simulator modules
- Configure service profiles, health endpoints and executable images
- Build all five applications individually and through the parent

### US00-04 Isolate service databases

As a developer, I want independent database ownership so a service cannot modify another service’s records.

[Design reference](../03-architecture/decisions/0005-database-ownership.md)

- Provision databases and runtime and migration roles
- Configure per-service Flyway histories and Keycloak ownership
- Test clean startup, restart and denied cross-service access

### US00-05 Standardize API errors and diagnostics

As a developer, I want traceable errors so I can follow a failed request across services.

[Design reference](../03-architecture/rest-api-standard.md)

- Implement Problem Details and correlation IDs
- Configure structured logs, redaction and health metrics
- Add formatting, architecture and error response tests

### US00-06 Run only required services

As a developer, I want selective local startup so I can work within 8 GB of RAM.

[Design reference](../03-architecture/local-deployment.md)

- Define Compose profiles and isolated environment examples
- Add PowerShell launch helpers for container and IDE workflows
- Verify routing and volume persistence after restart

## E01 Portal foundation

Give both Angular portals a shared set of accessible controls and a consistent way to call the backend.

[Phase reference](../03-architecture/frontend-architecture.md) · v0.1.0

### US01-01 Build the portal shells

As a portal user, I want navigation suited to my device and role so I can reach my work quickly.

[FR-SCP-01](../02-requirements/simulation-scope.md#fr-scp-01)

- Configure lazy routes in both Angular apps
- Build mobile customer and desktop employee navigation
- Check responsive layouts and keyboard focus

### US01-02 Share controls and themes

As a portal user, I want consistent forms and themes so I can recognize actions in both portals.

[Design reference](../03-architecture/portal-design.md)

- Create shared UI, core and utility libraries
- Integrate PrimeNG, Tailwind, Lucide and light and dark themes
- Test a shared form and table in both apps

### US01-03 Connect typed API clients

As a developer, I want generated clients so the portals stay aligned with the REST contracts.

[Design reference](../03-architecture/frontend-architecture.md)

- Generate an Angular client from a sample OpenAPI contract
- Add HttpClient interceptors for CSRF, errors, correlation and command keys
- Test pagination and prevent automatic financial retries

### US01-04 Manage feature state

As a portal user, I want a predictable multi-step form so navigation preserves my current progress.

[Design reference](../03-architecture/frontend-verification.md)

- Build a typed form with a feature-scoped NgRx Signal Store
- Use RxJS to cancel stale searches and clear state on logout
- Test loading, recovery and production bundle budgets

## E02 Identity and access

Authenticate customers and staff separately and enforce access throughout each session.

[Phase reference](../04-modules/01-identity-access/README.md) · v0.2.0

### US02-01 Authenticate customers and applicants

As a customer, I want secure email sign-in so I can access my own banking records.

[FR-IAM-01](../04-modules/01-identity-access/README.md#fr-iam-01)

- Configure the customer realm and branded login
- Connect the BFF to Keycloak and Redis sessions
- Verify password and email OTP sign-in and applicant restrictions

### US02-02 Manage customer MFA and recovery

As a customer, I want recovery options so losing my second factor does not permanently lock me out.

[FR-IAM-01](../04-modules/01-identity-access/README.md#fr-iam-01)

- Implement verified TOTP enrollment and preference changes
- Issue recovery codes and support branch-assisted recovery
- Test recovery code reuse and invalid verification

### US02-03 Activate employee access

As an employee, I want an invitation and mandatory MFA so I can sign in with my staff identity.

[FR-IAM-02](../04-modules/01-identity-access/README.md#fr-iam-02)

- Configure the employee realm and expiring invitations
- Support employee ID or email sign-in with TOTP
- Test expired invitations and approved MFA recovery

### US02-04 Control sessions and permissions

As a portal user, I want session controls so I can revoke unfamiliar access.

[FR-IAM-03](../04-modules/01-identity-access/README.md#fr-iam-03) · [FR-SCP-01](../02-requirements/simulation-scope.md#fr-scp-01)

- Expose permitted actions, session history and revocation
- Apply backend permissions, Angular guards and expiry warnings
- Verify revocation and logout across tabs

### US02-05 Protect login and password recovery

As a portal user, I want alerts and limited recovery attempts so suspicious access is visible.

[FR-IAM-03](../04-modules/01-identity-access/README.md#fr-iam-03) · [FR-RPT-04](../04-modules/15-reporting/README.md#fr-rpt-04)

- Apply lockouts and Redis-backed rate limits
- Implement single-use password recovery and suspicious login alerts
- Audit successful and denied attempts without secrets

### US02-06 Verify a payment instruction

As a customer, I want a transaction-specific OTP so a code cannot approve changed payment details.

[FR-IAM-04](../04-modules/01-identity-access/README.md#fr-iam-04)

- Bind a challenge to the operation, amount and destination
- Enforce expiry, attempt limits and single use
- Reject changed instructions and concurrent code reuse

## E03 Organization and approvals

Set up branches, staff and independent decisions with a visible approval history.

**E02 integration and verification during E03.** Carry the [identity acceptance criteria](../04-modules/01-identity-access/README.md#fr-iam-01) through the existing stories. Keep each E02 criterion open until its evidence is recorded in [implementation status](implementation-status.md).

| When | Work included |
| --- | --- |
| US03-01 bootstrap | Connect both authenticated portals to normal local Compose startup. Provide repeatable, local-only synthetic customer and employee setup. Document how to sign in and verify separate access. |
| US03-02 through US03-04 | Connect approved appointments to invitations and verified recovery to independent decisions. Verify branch scope, employee session replacement and invalidation after transfers, manager changes and deactivation. |
| Before E03 closes | Complete outstanding MFA and session notifications, password screening and provider revocation checks. Exercise customer and employee browser journeys, including recovery, lockout and cross-tab logout. Verify payment OTP expiry, changed instructions and concurrent reuse with synthetic pending instructions. Run backend, frontend and integration suites and publish a manual verification guide with results and remaining gaps. |

Use synthetic instructions until payment execution is delivered. Keep the existing story and task numbering.

[Phase reference](../04-modules/08-approvals/design.md) · v0.2.0

### Identity acceptance before E03 closes

Keep E02 open until the [implementation record](implementation-status.md) links each requirement to a result for the current revision. The remaining E03 stories include these checks. No extra Taiga numbering is implied.

| Existing story | E02 work and evidence required |
| --- | --- |
| US03-04 Transfers | AC-IAM-02 and AC-IAM-03. Exercise real invitations, activation replay, staff session replacement and notification, suspension, departure, transfer and manager replacement. Reuse the previous session against the former branch and require denial. |
| US03-05 Approval inbox | AC-IAM-01 and AC-IAM-03. Route verified employee recovery to the independent approver with the right branch and role. Check self-approval denial, provider session revocation, fresh MFA and audit history. |
| US03-06 Corrections and expiry | AC-IAM-01 and login protection. Complete MFA change and session alerts, password screening, lockout and reset replay. Exercise expiry, resend, attempt limits, abandoned recovery, Redis failure and cross-tab logout in both portals. |
| US03-07 Approved execution | AC-IAM-04. Use synthetic instructions for payment OTP edits, expiry, simultaneous submission, replay and rollback. Run the full backend, frontend and identity suites. Record manual browser journeys for both portals, service restart and volume reuse, provider sign-out and HTTPS rollout readiness. Review every remaining E02 gap before closing either epic. |

### US03-01 Bootstrap banking administration

As an operations manager, I want two independent administrator identities so maker-checker decisions are possible.

[FR-ORG-01](../04-modules/02-organization-employees/README.md#fr-org-01)

- Seed two operations managers once
- Connect employee identities to permissions
- Repeat bootstrap and verify no duplicate users

### US03-02 Manage branches

As an operations manager, I want a controlled branch lifecycle so responsibilities are assigned before opening or closing.

[FR-ORG-01](../04-modules/02-organization-employees/README.md#fr-org-01) · [FR-ORG-02](../04-modules/02-organization-employees/README.md#fr-org-02)

- Create branch records and appoint managers
- Implement lifecycle transitions and branch directory caching
- Block closure while accounts, employees or obligations remain

### US03-03 Appoint and manage staff

As a branch manager, I want reviewed staff appointments so my branch can operate.

[FR-ORG-01](../04-modules/02-organization-employees/README.md#fr-org-01)

- Submit officer and teller appointment requests
- Route approvals to operations and trigger invitations
- Verify branch scope and deactivation safeguards

### US03-04 Transfer an employee

As a branch manager, I want a traceable handover so both branches confirm the assignment.

[FR-ORG-03](../04-modules/02-organization-employees/README.md#fr-org-03)

- Collect source, destination and operations decisions
- Preserve assignment history and justified overrides
- Test rejection, active drawer restrictions and manager replacement

### US03-05 Review approval requests

As a checker, I want a scoped queue so I can inspect evidence before deciding.

[FR-APR-01](../04-modules/08-approvals/README.md#fr-apr-01)

- Deploy a Flowable workflow and record task ownership
- Build inbox, submitted requests and read-only workflow timeline
- Test simultaneous decisions and self-approval denial

### US03-06 Correct and expire requests

As a requester, I want clear feedback so I can correct or cancel pending requests.

[FR-APR-02](../04-modules/08-approvals/README.md#fr-apr-02)

- Add reasoned return, rejection and cancellation
- Invalidate approvals on material edits
- Test reminders, escalation and expiry after restart

### US03-07 Execute approved work

As an approver, I want execution status so I can distinguish approval from completion.

[FR-APR-03](../04-modules/08-approvals/README.md#fr-apr-03)

- Recheck permissions and business conditions before execution
- Separate automatic execution from physical confirmation
- Show failed executions and test safe retry

## E04 Messaging and notifications

Deliver committed events to the right recipients and recover from delivery failures.

[Phase reference](../03-architecture/kafka-standard.md) · v0.3.0

### US04-01 Publish committed events

As a developer, I want durable business events so a Kafka outage cannot lose a committed change.

[FR-NTF-03](../04-modules/14-notifications/README.md#fr-ntf-03)

- Configure KRaft topics, groups and event schemas
- Write outbox events in the business transaction
- Interrupt publication and verify restart recovery

### US04-02 Recover failed consumers

As an operations manager, I want controlled event replay so a failed consumer can recover safely.

[Design reference](../03-architecture/kafka-standard.md)

- Persist consumer receipts with local changes
- Add bounded retries and restricted dead-letter handling
- Audit replay and verify duplicate delivery has one effect

### US04-03 Deliver email and in-app notices

As a customer, I want timely notices so I know when banking operations complete.

[FR-NTF-03](../04-modules/14-notifications/README.md#fr-ntf-03)

- Resolve recipients and render masked Thymeleaf templates
- Configure Spring Mail, Mailpit and SMTP delivery
- Verify one delivery per channel and independent OTP handling

### US04-04 Recover failed notifications

As an operations manager, I want delivery history so I can retry eligible failed messages.

[FR-NTF-03](../04-modules/14-notifications/README.md#fr-ntf-03)

- Persist attempt history and schedule Quartz retries
- Build the failed delivery console
- Reject concurrent retries and expired activation or OTP replay

### US04-05 Use the notification inbox

As a portal user, I want live unread counts and history so I can catch up after reconnecting.

[FR-NTF-01](../04-modules/14-notifications/README.md#fr-ntf-01)

- Expose history, read state, dismissal and unread counts
- Connect both portals to authenticated SSE
- Test missed updates and protected navigation

### US04-06 Choose notification preferences

As a portal user, I want control of optional email so I receive the updates I need.

[FR-NTF-02](../04-modules/14-notifications/README.md#fr-ntf-02)

- Expose channel preferences and mandatory categories
- Build preference controls in both portals
- Verify opting out preserves required messages

## E05 Ledger and account foundation

Keep balances, reservations and double-entry journals consistent under concurrent requests.

[Phase reference](../04-modules/06-ledger-treasury/design.md) · v0.4.0

### US05-01 Initialize the chart of accounts

As an operations manager, I want opening balances I can verify before allocating bank funds.

[FR-LED-01](../04-modules/06-ledger-treasury/README.md#fr-led-01)

- Define ledger accounts and normal balances
- Post opening capital once using a stable reference
- Reconcile initial assets and equity after repeated startup

### US05-02 Allocate treasury funds

As a branch manager, I want approved cash allocations so my branch can fund teller drawers.

[FR-LED-01](../04-modules/06-ledger-treasury/README.md#fr-led-01)

- Build treasury allocation and return requests
- Require independent approval and receipt confirmation
- Verify both cash locations and journal entries

### US05-03 Post balanced transactions

As a bank accountant, I want atomic journal entries so financial records remain balanced.

[FR-LED-01](../04-modules/06-ledger-treasury/README.md#fr-led-01) · [FR-RPT-04](../04-modules/15-reporting/README.md#fr-rpt-04)

- Implement posting purposes and debit and credit lines
- Enforce balance checks and immutable posted records
- Test rollback, repeated requests and linked audit records

### US05-04 Track balances and reservations

As a customer, I want separate posted, held and available amounts so I know what I can spend.

[FR-ACC-02](../04-modules/05-accounts/README.md#fr-acc-02)

- Create account products and deposit ledger mappings
- Implement reserve, release and consume under lock
- Race debits against a limited balance and verify one winner

### US05-05 Reverse a posting

As a banking officer, I want an approved correction so I can fix an error without altering history.

[FR-LED-04](../04-modules/06-ledger-treasury/README.md#fr-led-04)

- Capture the journal reference and reversal reason
- Check funds and obtain independent approval
- Verify compensating entries and reject partial or duplicate reversals

## E06 Onboarding and customer accounts

Take an applicant from verified registration to an active account and ongoing account servicing.

[Phase reference](../04-modules/03-onboarding-kyc/README.md) · v0.4.0

### US06-01 Store private KYC documents

As an applicant, I want protected evidence uploads so only authorized reviewers can access my documents.

[FR-ONB-01](../04-modules/03-onboarding-kyc/README.md#fr-onb-01)

- Validate the self-hosted storage provider with the AWS SDK
- Check file signatures, limits and ownership and preserve versions
- Test interrupted uploads and unauthorized downloads

### US06-02 Submit an account application

As an applicant, I want a resumable application so I can provide KYC information in stages.

[FR-ONB-01](../04-modules/03-onboarding-kyc/README.md#fr-onb-01)

- Verify email and persist drafts
- Build branch and product selection with evidence upload
- Submit the application and display tracking status

### US06-03 Enter an assisted application

As a banking officer, I want a branch intake form so I can help applicants without online access.

[FR-ONB-01](../04-modules/03-onboarding-kyc/README.md#fr-onb-01)

- Capture applicant details and verified documents
- Record the assisting officer and branch
- Check duplicate applications and shared queue visibility

### US06-04 Review KYC and request corrections

As a banking officer, I want a shared queue so incomplete applications return to the right applicant.

[FR-ONB-02](../04-modules/03-onboarding-kyc/README.md#fr-onb-02)

- Support pickup, manager reassignment and evidence review
- Request corrections with remarks and track revisions
- Verify resubmission and reject stale approval

### US06-05 Open the first account

As an approved applicant, I want one active account so I can begin banking after approval.

[FR-ONB-03](../04-modules/03-onboarding-kyc/README.md#fr-onb-03) · [FR-ACC-01](../04-modules/05-accounts/README.md#fr-acc-01)

- Collect the branch manager decision and create the customer once
- Coordinate first-account creation and set the primary account
- Recover a lost response and verify identity upgrade or assisted activation

### US06-06 Manage additional accounts

As a customer, I want a choice of accounts so I can organize my funds.

[FR-ACC-01](../04-modules/05-accounts/README.md#fr-acc-01)

- Reuse verified KYC and request an additional account
- Route officer review and destination manager approval
- Show account summaries and enforce one primary account

### US06-07 Update my profile and nominee

As a customer, I want verified changes so my contact and nominee details stay current.

[FR-SRV-01](../04-modules/13-service-requests/README.md#fr-srv-01)

- Build direct profile edits and nominee management
- Verify email and mobile changes against the existing identity
- Route evidence-based corrections through a linked request and approval

### US06-08 Apply account restrictions

As a customer, I want an immediate debit freeze so I can stop outgoing payments.

[FR-ACC-02](../04-modules/05-accounts/README.md#fr-acc-02)

- Add the customer freeze control and status display
- Implement administrative freeze and release approvals
- Test overlapping restrictions and existing payment holds

### US06-09 Reactivate or transfer an account

As a customer, I want continued access after inactivity or a branch move.

[FR-ACC-03](../04-modules/05-accounts/README.md#fr-acc-03)

- Detect dormancy from qualifying customer activity
- Route reactivation through officer and manager checks
- Require both managers for a servicing branch transfer

### US06-10 Close an account safely

As a customer, I want closure checks so funds and unresolved obligations are preserved.

[FR-ACC-04](../04-modules/05-accounts/README.md#fr-acc-04)

- Show closure blockers and handle primary account replacement
- Require manager approval and an interest settlement check
- Test residual balances and repeat the closure test after Phase 11

## E07 Branch cash operations

Track cash from the vault to a teller drawer and back through a reconciled session.

[Phase reference](../04-modules/07-teller-cash/README.md) · v0.5.0

### US07-01 Open and fund a teller drawer

As a teller, I want an approved opening balance so I can start a cash session.

[FR-LED-02](../04-modules/06-ledger-treasury/README.md#fr-led-02)

- Request allocation and confirm receipt
- Support top-ups and cash returns
- Prevent concurrent sessions and excessive drawer balances

### US07-02 Accept a cash deposit

As a teller, I want verified deposits so the correct account receives cash.

[FR-LED-02](../04-modules/06-ledger-treasury/README.md#fr-led-02) · [FR-LED-01](../04-modules/06-ledger-treasury/README.md#fr-led-01)

- Verify the account including permitted cross-branch access
- Check drawer limits and obtain required approval
- Confirm physical receipt and reconcile the customer and drawer balances

### US07-03 Process a cash withdrawal

As a teller, I want funds and drawer checks so I can pay out only approved cash.

[FR-LED-02](../04-modules/06-ledger-treasury/README.md#fr-led-02) · [FR-APR-03](../04-modules/08-approvals/README.md#fr-apr-03)

- Check identity, restrictions, available balance and cash limits
- Route high values to the branch manager and capture teller confirmation
- Test insufficient drawer cash and duplicate confirmation

### US07-04 Issue a cash receipt

As a customer, I want a downloadable receipt so I can verify a completed deposit or withdrawal.

[FR-TRF-05](../04-modules/09-transfers/README.md#fr-trf-05)

- Create the masked JasperReports cash template
- Generate receipts from committed transaction snapshots
- Deny access to incomplete or unrelated transactions

### US07-05 Reconcile a teller session

As a teller, I want a counted close so shortages and surpluses are investigated.

[FR-LED-03](../04-modules/06-ledger-treasury/README.md#fr-led-03)

- Compare declared cash with expected drawer totals
- Route discrepancies for investigation and approved adjustment
- Confirm the vault return before closing the session

## E08 Internal transfers

Let customers and authorized staff move funds between NexusBank accounts safely.

[Phase reference](../04-modules/09-transfers/design.md) · v0.6.0

### US08-01 Register beneficiaries

As a customer, I want verified recipients so I can reuse trusted account details.

[FR-TRF-01](../04-modules/09-transfers/README.md#fr-trf-01)

- Resolve masked names and enforce unique nicknames and destinations
- Require OTP and cooling before first use
- Test renaming, removal and destination replacement

### US08-02 Send an internal transfer

As a customer, I want an immediate transfer between eligible accounts so funds arrive once.

[FR-TRF-01](../04-modules/09-transfers/README.md#fr-trf-01) · [FR-TRF-02](../04-modules/09-transfers/README.md#fr-trf-02)

- Support own, registered and one-time destinations
- Check limits, funds, verification and risk before posting
- Verify atomic debit and credit under concurrent submissions

### US08-03 Approve assisted and high-value payments

As a branch manager, I want independent review so sensitive transfers have valid authorization.

[FR-TRF-02](../04-modules/09-transfers/README.md#fr-trf-02)

- Capture consent for assisted transfers
- Route high-value and assisted requests to the correct manager
- Verify clearance never bypasses outstanding approvals

### US08-04 Schedule a payment

As a customer, I want one-off or recurring instructions so I can plan payments.

[FR-TRF-04](../04-modules/09-transfers/README.md#fr-trf-04)

- Persist verified schedules and end conditions with Quartz
- Add pause, resume, edit and cancellation controls
- Race manual and scheduled triggers and test missed occurrences

### US08-05 Track and cancel transfers

As a customer, I want payment history so I can cancel eligible payments and download receipts.

[FR-TRF-05](../04-modules/09-transfers/README.md#fr-trf-05)

- Add search, status and transaction details
- Serialize cancellation against dispatch
- Generate a masked PDF only after completion

## E09 External payments

Simulate external payments and recover uncertain outcomes without charging twice.

[Phase reference](../04-modules/10-payment-simulator/README.md) · v0.7.0

### US09-01 Control payment simulations

As an operations manager, I want repeatable external outcomes so I can demonstrate recovery.

[FR-TRF-03](../04-modules/09-transfers/README.md#fr-trf-03) · [FR-SCP-02](../02-requirements/simulation-scope.md#fr-scp-02)

- Build the separate simulator with fictional bank accounts
- Add audited controls for all ten scenarios and delays
- Verify inactive destinations and unauthorized controls are rejected

### US09-02 Submit an external payment

As a customer, I want a verified external payment with a visible fee so I can confirm the total.

[FR-TRF-01](../04-modules/09-transfers/README.md#fr-trf-01) · [FR-TRF-03](../04-modules/09-transfers/README.md#fr-trf-03)

- Integrate directory lookup and the payment quote
- Reserve principal and fee and send an authenticated request
- Record the processor reference and display pending status

### US09-03 Recover uncertain payments

As a customer, I want a traceable timeout so I can check my payment without paying twice.

[FR-TRF-03](../04-modules/09-transfers/README.md#fr-trf-03)

- Authenticate callbacks and deduplicate them against inquiry results
- Apply Resilience4j to status lookup and retain uncertain holds
- Verify late success, missing callbacks and confirmed failure

### US09-04 Reconcile external settlement

As an operations manager, I want separate settlement tracking so failed settlement cannot debit a customer twice.

[FR-TRF-03](../04-modules/09-transfers/README.md#fr-trf-03) · [FR-FIN-03](../04-modules/12-finance/README.md#fr-fin-03)

- Fund the settlement asset and post payment and settlement separately
- Run periodic and manual reconciliation with escalation
- Test early settlement, delay and failure against the ledger

## E10 Fraud and disputes

Detect suspicious activity, protect accounts and resolve disputed transactions.

[Phase reference](../04-modules/11-risk-disputes/design.md) · v0.8.0

### US10-01 Configure and preview risk rules

As an operations manager, I want versioned scoring so I can evaluate policy changes before activation.

[FR-RSK-01](../04-modules/11-risk-disputes/README.md#fr-rsk-01)

- Compute signals in Java and SQL and evaluate Flowable DMN
- Require independent approval for policy changes
- Verify score boundaries and a preview with no side effects

### US10-02 Review suspicious transactions

As a risk analyst, I want an explained alert queue so I can investigate suspicious activity.

[FR-RSK-02](../04-modules/11-risk-disputes/README.md#fr-rsk-02) · [FR-RSK-01](../04-modules/11-risk-disputes/README.md#fr-rsk-01)

- Connect live risk checks to cash and transfer workflows
- Add assignment, evidence, notes and analyst decisions
- Verify clearance, blocking, expiry and uncertain payment holds

### US10-03 Protect an account temporarily

As a risk analyst, I want a justified temporary freeze so I can limit further exposure.

[FR-RSK-03](../04-modules/11-risk-disputes/README.md#fr-rsk-03)

- Record the case, reason and freeze expiry
- Require operations approval for extension or early release
- Verify expiry preserves independent restrictions

### US10-04 Raise a transaction dispute

As a customer, I want a claim linked to a completed transaction so I can submit evidence.

[FR-RSK-04](../04-modules/11-risk-disputes/README.md#fr-rsk-04)

- Support customer and staff filing with a linked ticket
- Check the 90-day window and one active case per transaction
- Route by category and allow protected evidence and replies

### US10-05 Resolve a dispute

As an assigned investigator, I want a controlled resolution so valid corrections receive independent approval.

[FR-RSK-04](../04-modules/11-risk-disputes/README.md#fr-rsk-04)

- Record findings and a customer-safe outcome
- Link approved reversal, refund or settlement correction
- Test failed corrections and reopening on new evidence

## E11 Interest, charges and financial jobs

Run financial processing reliably across restarts and reconcile discrepancies.

[Phase reference](../04-modules/12-finance/operations.md) · v0.8.0

### US11-01 Accrue and credit interest

As a savings customer, I want accurate interest for each eligible day so my monthly credit is correct.

[FR-FIN-01](../04-modules/12-finance/README.md#fr-fin-01) · [FR-ACC-04](../04-modules/05-accounts/README.md#fr-acc-04)

- Calculate closing balances and daily accrual using effective rates
- Post monthly credits and settle unpaid accrual at closure
- Test leap years, full freezes and duplicate runs

### US11-02 Collect and waive charges

As a banking officer, I want visible outstanding fees so I can assist with collection or waiver.

[FR-FIN-02](../04-modules/12-finance/README.md#fr-fin-02)

- Assess eligible monthly charges and retry oldest first
- Route waiver requests and approved refunds through the ledger
- Verify insufficient funds and concurrent waiver and collection

### US11-03 Investigate reconciliation differences

As an operations manager, I want traceable discrepancies so I can verify corrective action.

[FR-FIN-03](../04-modules/12-finance/README.md#fr-fin-03)

- Compare ledger, balances, holds, cash, settlements, fees and interest
- Assign differences and require independent correction approval
- Keep failed rechecks open and preserve earlier observations

### US11-04 Operate financial jobs

As an operations manager, I want a job dashboard so I can inspect and recover failed processing.

[FR-FIN-04](../04-modules/12-finance/README.md#fr-fin-04)

- Configure Quartz triggers and checkpointed Spring Batch jobs
- Show execution history, counts, failures and permitted controls
- Verify a restart resumes from committed work

### US11-05 Recover missed financial dates

As an operations manager, I want ordered catch-up so downtime does not duplicate month-end processing.

[FR-FIN-04](../04-modules/12-finance/README.md#fr-fin-04) · [FR-SCP-02](../02-requirements/simulation-scope.md#fr-scp-02)

- Identify missing dates and replay prerequisites chronologically
- Skip unstarted overdue customer payments and notify owners
- Repeat recovery across month-end and compare postings

## E12 Customer support and announcements

Route customer requests, track deadlines and communicate outcomes.

[Phase reference](../04-modules/13-service-requests/README.md) · v0.9.0

### US12-01 Submit and route a service ticket

As a customer, I want one place to request help and track the responsible team.

[FR-SRV-02](../04-modules/13-service-requests/README.md#fr-srv-02)

- Build intake for requests, complaints, enquiries and feedback
- Route by home branch, account branch or central queue
- Link existing owner workflows and test cancellation races

### US12-02 Respond to a ticket

As a support officer, I want a threaded conversation so I can request evidence and record private notes.

[FR-SRV-02](../04-modules/13-service-requests/README.md#fr-srv-02)

- Add scoped claim, assignment and reassignment
- Implement messages, protected attachments and internal notes
- Refresh unread activity and verify customer visibility restrictions

### US12-03 Manage resolution deadlines

As a branch manager, I want timely reminders so overdue requests reach the right manager.

[FR-SRV-03](../04-modules/13-service-requests/README.md#fr-srv-03)

- Calculate priority deadlines and pause during customer waits
- Send reminders and escalate overdue work
- Test weekend elapsed time, reassignment and restart

### US12-04 Accept or reopen a resolution

As a customer, I want a review window so I can respond to an incomplete resolution.

[FR-SRV-03](../04-modules/13-service-requests/README.md#fr-srv-03)

- Show resolution summaries and acceptance controls
- Implement seven-day closure, reopening and linked follow-up tickets
- Collect optional ratings and show manager aggregates

### US12-05 Manage digital access

As a customer, I want verified activation and deactivation so I can control online access independently of my accounts.

[FR-SRV-04](../04-modules/13-service-requests/README.md#fr-srv-04)

- Verify identity and update the existing access link
- Revoke sessions on deactivation
- Test retained branch access and reactivation without a duplicate identity

### US12-06 Publish an announcement

As an operations manager, I want targeted notices so the intended audience receives updates on time.

[FR-NTF-02](../04-modules/14-notifications/README.md#fr-ntf-02)

- Create immediate and scheduled announcements
- Resolve branch and recipient filters and enforce expiry
- Verify overlapping audiences and delivery history

## E13 Reporting and audit

Explain financial results and give auditors an independent remediation workflow.

[Phase reference](../04-modules/15-reporting/design.md) · v0.9.0

### US13-01 View banking dashboards

As a portal user, I want a dashboard suited to my role so I can see relevant activity.

[FR-RPT-01](../04-modules/15-reporting/README.md#fr-rpt-01)

- Query live balances and refresh analytical summaries
- Build role-specific dashboards with accessible ECharts alternatives
- Verify branch scope, refresh time and customer ownership

### US13-02 Export reports

As an authorized employee, I want filtered reports so I can download the records I am permitted to review.

[FR-RPT-01](../04-modules/15-reporting/README.md#fr-rpt-01)

- Implement predefined queries, filters, paging and sorting
- Render PDF and CSV with background handling for large exports
- Test masking, download authorization and seven-day expiry

### US13-03 Generate account statements

As a customer, I want monthly and custom statements so I can reconcile my account.

[FR-RPT-02](../04-modules/15-reporting/README.md#fr-rpt-02)

- Generate and preserve monthly statement PDFs
- Add custom periods, history filters and authorized branch assistance
- Verify running balances and the 12-month limit

### US13-04 Produce financial reports

As an operations manager, I want balanced financial statements so I can explain the bank’s position.

[FR-RPT-03](../04-modules/15-reporting/README.md#fr-rpt-03)

- Calculate trial balance, income and balance sheet at one cutoff
- Schedule predefined reports and notify recipients
- Open a discrepancy for incomplete or unbalanced inputs

### US13-05 Trace business actions

As an auditor, I want a masked event history so I can follow an action across services.

[FR-RPT-04](../04-modules/15-reporting/README.md#fr-rpt-04)

- Consolidate authorized audit records with source identity
- Filter by actor, target, action, period and correlation ID
- Test rollback evidence, immutable records and audited exports

### US13-06 Manage audit findings

As an auditor, I want a remediation history so I can verify corrective evidence independently.

[FR-RPT-05](../04-modules/15-reporting/README.md#fr-rpt-05)

- Assign severity, manager and deadline
- Collect evidence and escalate overdue findings
- Restrict closure and reopening to auditors and preserve history

## E14 Portfolio release

Verify the complete simulation and prepare a repeatable portfolio demonstration.

[Phase reference](portfolio-demonstration-guide.md) · v1.0.0

### US14-01 Prepare realistic synthetic data

As a developer, I want repeatable sample records so I can exercise the full banking lifecycle.

[FR-SCP-02](../02-requirements/simulation-scope.md#fr-scp-02)

- Generate small and standard Datafaker workloads
- Verify ownership, record counts and ledger balances
- Document safe repeatable fixture preparation

### US14-02 Verify security and browser journeys

As a developer, I want evidence that both portals enforce business and access rules.

[Design reference](testing-strategy.md)

- Run multi-role Playwright and accessibility checks
- Exercise denied actions, replay and session expiry
- Map results and open defects to the 48 acceptance scenarios

### US14-03 Measure local capacity

As a developer, I want measured performance so I can select settings for the 8 GB host.

[Design reference](../03-architecture/technology-validation.md)

- Enable optional metrics and tracing and inspect sanitized telemetry
- Run normal and peak k6 workloads with resource measurements
- Tune measured bottlenecks and repeat the same workload

### US14-04 Rehearse service recovery and deployment

As a developer, I want a verified deployment so I can recover from expected local failures.

[Design reference](../03-architecture/local-deployment.md)

- Test selected dependency outages and missed-job recovery
- Verify dev and prod isolation and public portal routing
- Record deployed revision, limitations and recovery evidence

### US14-05 Prepare the portfolio release

As a project owner, I want a repeatable demonstration so I can explain my design decisions in interviews.

[Design reference](portfolio-demonstration-guide.md)

- Rehearse the approved synthetic banking journey
- Collect screenshots, diagrams and sanitized test evidence
- Update the README and prepare v1.0.0 release notes
