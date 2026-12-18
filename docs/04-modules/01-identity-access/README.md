# Identity and access

[Module index](../README.md) | Gateway and identity owners | [Data model](data-model.md) | [Contracts and tests](contracts.md)

Separate customer and employee access while enforcing role, branch, ownership and independent approval checks.

[Business objective BR-IAM](../../01-product/business-requirements.md) · [Rule RULE-IAM and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> Use separate customer and employee realms. Assume employees and customers are distinct people. Authorization is enforced server-side. A login lock never freezes funds.

## Identity architecture and ownership

Discussion 20.1 establishes the following design within the existing five applications. No additional identity microservice is planned. Use distinct synthetic people for employee and customer scenarios. Matching across realms and personal banking restrictions for employees are [future scope FS-15](../../01-product/future-scope.md#identity-and-access).

| Owner | Responsibility |
|---|---|
| Keycloak | Host branded sign-in, verification, recovery, MFA and activation pages with separate themes for the customer and employee realms. Manage credentials and identity sessions. |
| Gateway / BFF | Use a separate client for each portal. Store server-side browser sessions using Spring Session Redis. Keep OAuth tokens out of Angular. |
| Customer Service | Map applicant and customer identities in `customer.customer_identities`. Own profile, onboarding status and digital banking access. |
| Core Banking | Map employees in `organization.employee_identities`. Own immutable employee IDs, employment status, fixed roles, branch assignments and business permissions. Synchronize coarse roles to Keycloak. |
| Notification Service | Deliver security notices without exposing credentials or verification codes in notification history. |

Identify a login by the unique pair of issuer and subject in its owning service. Keep email mutable. Customers begin registration in the portal, complete credential setup and email verification in Keycloak, then return to the portal for onboarding. Approval upgrades the applicant's existing association after first-account confirmation. Branch-assisted customers can exist without a login.

Customers change their email through verified procedures. Authorized management updates employee email. Preserve the identity association and invalidate affected sessions after security-sensitive changes. Services enforce current business permissions even when a synchronized role is stale.

Track digital banking access (not activated, activation pending, active, suspended or deactivated) independently of customer and account status. Track employee access (invitation pending, active, suspended or revoked) independently of employment records.

## Registration, login and activation

Discussion 20.2 · Agreed portal flows for FR-IAM-01 through FR-IAM-03 and [customer onboarding](../03-onboarding-kyc/README.md).

### Portal entry points

The Customer Portal opens on a public page with a NexusBank introduction, Savings and Current account details, current interest rates and charges, a branch directory and FAQs. Provide three primary actions — **Open Account**, **Login** and **Activate Digital Banking**. The Employee Portal opens directly into its branded authentication flow. Employees have no self-registration path.

### Online registration

```mermaid
sequenceDiagram
    actor A as Applicant
    participant P as Customer Portal
    participant B as Gateway BFF
    participant K as Customer realm
    participant C as Customer Service
    A->>P: Open Account
    P->>B: Start registration
    B-->>A: Redirect to hosted registration
    A->>K: Email, password, confirmation and consent
    K-->>A: Email verification link
    A->>K: Verify email and complete required authentication
    K-->>B: Return through browser callback
    B->>C: Resolve verified applicant identity
    C->>C: Create or resume the current draft
    C-->>B: Return application status
    B-->>P: Open onboarding dashboard
```

Collect acceptance of terms and the privacy notice at registration. Collect personal details and KYC evidence during onboarding. Block onboarding until email verification. Autosave draft progress and resume it on return. Expire abandoned drafts after 30 days. Keep submitted applications and rejected application history outside draft expiry. Rejected applicants can sign in, review the decision and reapply.

### Customer login and routing

Applicants and customers use email and password followed by email OTP or the selected TOTP method. The BFF establishes the portal session after authentication. Check digital access and business status independently.

| Situation | Portal outcome |
|---|---|
| Applicant, including rejected or pending completion | Application dashboard with status and eligible actions |
| Active digital access and active customer | Banking dashboard |
| Active digital access and restricted customer | Restricted dashboard showing permitted actions |
| Suspended or deactivated digital access | Deny banking access even if credentials were accepted |

### Existing customer activation

For self-service, collect the customer ID and registered email and complete identity verification. For assisted activation, a Banking Officer verifies the customer and initiates an invitation. Both paths send a time-limited link to the registered email. The customer sets a password through Keycloak and configures authentication preferences. Link the identity to the existing customer record. Preserve all accounts and never create a new onboarding application from activation.

### Employee activation

After employee approval, Core Banking generates the immutable employee ID, provisions the employee identity and sends the activation invitation. Require email verification, password setup and TOTP enrollment before opening the employee dashboard. Subsequent logins accept the employee ID or email plus password and TOTP.

### Link expiry and acceptance checks

| Link | Validity from issue |
|---|---|
| Registration email verification | 30 minutes |
| Customer digital activation | 24 hours |
| Employee activation | 24 hours |

Expired or consumed links cannot complete the action. Authorized reissue invalidates earlier links for the same purpose.

- Verify that an unverified user cannot submit KYC. Returning after verification resumes one draft even if the callback repeats.
- Confirm that draft expiry does not remove a submitted case or a previous rejection.
- Reissue an invitation, test both links and replay the newer one after activation. Only the first successful use of the latest valid link can change access.
- Interrupt employee setup before TOTP enrollment. Employee operations must remain inaccessible until enrollment completes.

## MFA, OTP and password recovery

Discussion 20.3 · Agreed simulation policies. Verify Keycloak support and extension requirements during integration.

Both portals provide Security Settings with password changes, active sessions, MFA management and the last 30 days of the user's own login history. The display window leaves retained audit history intact. Credential and MFA changes always trigger a security notification and audit event.

### Verification policies

| Purpose | Owner | Policy |
|---|---|---|
| Applicant and customer login | Keycloak | Password plus a six-digit email OTP valid for five minutes by default, or the selected authenticator TOTP |
| Employee login | Keycloak | Password plus mandatory authenticator TOTP |
| Beneficiary registration and transfers requiring OTP | Core Banking | Six-digit email OTP valid for three minutes and bound to the action and its details |
| Contact changes | Customer Service | Verify new email or use simulated mobile verification with the required identity checks |
| Password recovery | Keycloak | Single-use link valid for 15 minutes, with applicable MFA |

For issued email and simulated mobile codes, wait 30 seconds between sends. Limit generation to three per five minutes and verification to five attempts per issued code. Resending invalidates the previous code for that challenge. Authenticator TOTP follows its own validity window. Keep time-sensitive delivery separate from ordinary Kafka notifications.

Use Redis for rate limits and temporary challenge state. Losing that state must not grant additional attempts or authorize an operation. Keep durable authorization outcomes and audit records in PostgreSQL. Never include codes or recovery links in logs, audit records or notification history.

### Enrollment and recovery

1. Verify the customer's current authentication method before enrollment. Display the authenticator QR code and require a valid TOTP before enabling the method.
2. Issue ten single-use customer recovery codes. Regenerating the set invalidates all previous codes. If the authenticator is lost, use an unused recovery code or branch-assisted identity verification. Do not silently revert to email OTP.
3. For a forgotten password, accept the registered email and give the same confirmation regardless of account existence. After link verification and applicable MFA, set the new password, revoke all active sessions and notify the user.
4. Employees who lose their authenticator require [manager-authorized recovery](../../02-requirements/authorization-matrix.md), session revocation and fresh TOTP enrollment before access resumes. Customer recovery codes do not apply to employees.

### Acceptance checks

- A resend during the cooldown fails. A successful resend invalidates the older code. Expired, exhausted or consumed challenges cannot authorize an action.
- A recovery code works once. Regeneration invalidates even unused codes in the previous set.
- Reject an expired or reused reset link. After a successful reset, neither existing identity sessions nor BFF sessions grant access.
- Both portals limit login history to the signed-in user and the 30-day window. Disabling optional email updates leaves mandatory security notices enabled.

## Authorization enforcement

Discussion 20.4 · Define fixed permission names using Java enums or constants, with explicit role mappings based on the [authorization matrix](../../02-requirements/authorization-matrix.md). Dynamic role and permission administration is outside scope.

1. Angular uses functional guards, permission directives and role-specific menus. Show an access-denied page when navigation is forbidden.
2. The gateway validates the portal session and permitted route. The receiving service independently validates the caller and distinguishes delegated user actions from machine operations.
3. Apply Spring Security `@PreAuthorize` to protected service methods. Dedicated authorization components check resource ownership, current branch, assignment and operation-specific scope. Deny any action without an explicit grant.
4. Check current business state before committing a change, including employment status, active teller session, maker-checker independence and pending workflow stage. Record sensitive denials with the actor, operation, outcome and correlation ID, excluding secrets.

| Service | Enforcement examples |
|---|---|
| Customer Service | Applicant ownership, profile access, application branch and assigned verification work |
| Core Banking | Staff roles, financial permissions, account ownership, branch scope and approval eligibility |
| Notification Service | Recipient-only history and OM-only announcement publishing |
| Payment Simulator | OM-only scenario controls and distinct service permissions for payment processing |

Test direct API access independently of UI visibility. A teller can process an eligible cross-branch deposit without browsing unrelated accounts. A manager transferred to another branch loses access to the original queue. An Operations Manager can configure a simulator outcome but cannot use that role to post teller cash, verify KYC or approve their own request.

The [accepted identity data model](data-model.md) defines the identity mappings, invitation constraints and ownership of verification records.

See [identity interfaces and verification](contracts.md) for the proposed HTTP contracts, events, portal screens and acceptance tests for Discussion 20.6.

## FR-IAM-01

Support applicant and customer email login with password and email OTP by default. Offer verified TOTP enrollment and preference changes, recovery codes and branch-assisted recovery.

**AC-IAM-01** — A customer who chose TOTP cannot silently fall back to email. Enrollment and removal generate audit events and notifications.

## FR-IAM-02

Issue time-limited employee invitations, set passwords at activation and require TOTP for employee ID or email login. Require authorized recovery and fresh enrollment.

**AC-IAM-02** — A used invitation fails on replay. A second successful employee login ends the old session and notifies the employee.

## FR-IAM-03

Provide session listing and revocation, temporary lockouts, rate limiting, suspicious login alerts and single-use expiring password recovery.

**AC-IAM-03** — Suspension, resignation, termination, transfer, manager replacement and MFA recovery invalidate affected access. An old session cannot approve at the former branch.

## FR-IAM-04

Bind transaction OTP to operation, amount and beneficiary. Enforce expiry, attempt limits and single use independently from login.

**AC-IAM-04** — Changing the payee or amount invalidates the code. After a successful authorization, replaying that code cannot authorize another transfer.
