# Identity interfaces and verification

**Discussion 20.6 · Design draft.** This completes the interface design for [identity and access](README.md). Route names, payloads and event names are proposed for review against the project-wide API and event conventions. No endpoints or topics have been deployed.

## Portal entry and session lifecycle

Both Angular applications use their own origin and the same relative paths. The BFF selects the configured realm and client from the portal route. A browser cannot select an employee identity by supplying a role or employee ID.

```mermaid
sequenceDiagram
    actor User
    participant Portal
    participant BFF
    participant Keycloak
    participant Owner as Customer Service or Core Banking
    User->>Portal: Sign in
    Portal->>BFF: Start login
    BFF-->>User: Redirect to the portal realm
    User->>Keycloak: Complete hosted authentication
    Keycloak-->>BFF: Return through browser callback
    BFF->>Owner: Resolve verified issuer and subject
    Owner-->>BFF: Access status and permitted actions
    alt Eligible identity
        BFF->>BFF: Establish server-side session
        BFF-->>Portal: Redirect to the permitted destination
        Portal->>BFF: GET /api/v1/me
    else Missing or inactive employee identity
        BFF-->>Portal: Deny employee access
    end
```

Customer registration can initialize a verified applicant. A normal employee login cannot provision staff. Enforce the [session limits](../../02-requirements/business-rules.md#identity-defaults) after successful authentication. An interrupted employee login must leave the existing session intact.

## HTTP contracts

Paths are relative to each portal. The BFF owns browser redirects and sessions. Customer Service owns customer identity links. Core Banking owns employee access, approvals and transaction verification. Use the [data model](data-model.md) and [authorization matrix](../../02-requirements/authorization-matrix.md) for ownership and state checks.

| Method and path | Caller and input | Success |
|---|---|---|
| GET /auth/login | Either portal | 302 to hosted login |
| GET /auth/register | Customer Portal only | 302 to hosted registration |
| GET /auth/callback | Browser returning from the configured provider | 302 to the appropriate portal destination after validation |
| POST /auth/logout | Signed-in user | 204 after ending the current session |
| GET /api/v1/me | Signed-in user | 200 with identity category, access status, permitted actions and next screen |
| GET /api/v1/me/sessions | Signed-in user | 200 with own session references, current flag and last activity |
| DELETE /api/v1/me/sessions/{reference} | Session owner only | 204 after revocation. References are opaque handles distinct from cookie values. |
| GET /api/v1/me/login-history | Signed-in user, optional cursor | 200 with own last 30 days of timestamped outcomes and next cursor |
| POST /api/v1/customer-activations | Public, customer number and registered email | 202 with the same generic response for eligible and unknown details. Complete verification before issuing access. |
| POST /api/v1/customers/{id}/activation-invitations | Authorized officer after identity verification, verification reference | 202 with request reference |
| POST /api/v1/employees/{id}/activation-invitations | Approved provisioning process or authorized manager, approval reference | 202 with request reference |
| POST /api/v1/employees/{id}/mfa-recoveries | Authorized staff after identity verification, verification reference and reason | 202 with the independent approval request ID |
| POST /api/v1/transaction-challenges | Customer, action type and pending operation reference | 201 with challenge reference, expiry and earliest resend time |
| POST /api/v1/transaction-challenges/{id}/resend | Challenge owner | 202 after replacing the code within the allowed limits |
| POST /api/v1/transaction-challenges/{id}/verify | Challenge owner, submitted code | 200 with verification outcome and operation reference |

Use the same invitation operation for authorized reissue. Distinguish a deliberate reissue from a network retry with an idempotency key. Reuse the approval module for recovery decisions and the service request workflow for branch-assisted recovery or deactivation. Password reset, TOTP enrollment and recovery code management use hosted identity screens. Exact provider routes remain an integration task.

Core loads the pending operation and binds the challenge to its owner, action, amount and beneficiary as applicable. Verification records a single-use authorization for that operation. Execution must independently revalidate the operation, consume the authorization once and enforce remaining approval and risk checks. Verification alone never posts money.

### Example session response

```json
{
  "identityCategory": "APPLICANT",
  "digitalBankingStatus": "NOT_ACTIVATED",
  "permittedActions": ["VIEW_OWN_APPLICATION"],
  "nextScreen": "APPLICATION_STATUS"
}
```

Return only fields relevant to the current actor. The UI uses actions for navigation. Every service checks access again. Protect cookie-authenticated changes against CSRF. Use 400 for invalid input, 401 for an absent or expired session, 403 for denied actions, 409 for conflicting state, 410 for expired challenges and 429 for throttling. Return a stable code, safe message and correlation ID. Keep public recovery and activation replies generic.

## Business events

The owning service records business changes and outbox entries together. Translate provider-originated changes into local audit records once per provider event ID. Use [the agreed event delivery rules](../../03-architecture/decisions/0002-service-communication.md#business-events).

| Proposed event | Producer | Consumer behavior |
|---|---|---|
| `customer.digital-access.changed` | Customer Service | Notification Service sends a mandatory activation, suspension or deactivation notice. |
| `employee.access.changed` | Core Banking | Notification Service informs the affected employee of the access change. |
| `identity.credential.changed` | Identity owner after provider confirmation | Notify the owner of a password or MFA change. |
| `identity.login.alerted` | Identity owner after detecting a new or suspicious login | Notify the affected user once per alert. |
| `identity.session.replaced` | Core Banking after confirmed employee session replacement | Notify the employee that the previous session ended. |

Include event ID, type, schema version, UTC occurrence time, correlation ID, identity category, opaque recipient reference and change type. Exclude credentials, challenge values, session cookies and activation links. Use a single welcome notice for onboarding completion. Deliver time-sensitive codes independently of the business event queue. Access revocation must take effect even if Kafka or notification delivery is delayed.

## Screens and acceptance tests

| Requirement | Screen and owner | Verification |
|---|---|---|
| FR-IAM-01 | Customer Portal landing, activation and application status. Keycloak registration and MFA setup. | Register online, repeat the callback and verify a single draft. Complete approval and confirm the same login gains banking access. Activate a branch customer without creating another account. |
| FR-IAM-02 | Employee invitation, hosted password and TOTP setup, role dashboard | Reject an expired or superseded invitation. Interrupt enrollment and confirm access stays pending. Complete MFA and verify only one employee session remains. |
| FR-IAM-03 | Both portals' Security Settings, session list, login history and access-denied pages. Employee recovery approval queue. | Test session revocation, branch transfer, suspended access, recovery code reuse and an independent manager's recovery decision. Verify the history window and denial of another user's session reference. |
| FR-IAM-04 | Customer Portal transaction confirmation, resend timer and result | Check cooldown, expiry, attempt exhaustion, changed beneficiary, changed amount and simultaneous verification. Confirm one authorization and no duplicate posting. |

Use MockMvc for authorization and response contracts, PostgreSQL and Redis integration tests for persistence and concurrency, Vitest for UI state, and Playwright for separate applicant, customer and employee sessions. Exercise provider redirects and invalidation against a test realm before treating the flows as verified.

## Remaining integration decisions

Validate Keycloak email OTP support, hosted recovery flows, invitation invalidation, session revocation and identity event ingestion. Confirm the idempotency and error conventions, event routing and schema versions when producing OpenAPI and AsyncAPI files. Finalize screen layouts during portal design.
