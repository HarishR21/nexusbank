# Customer identity

The [realm](realms/customers-realm.json), [email authenticator](providers/email-otp/src/main/java/tech/harishr/identity/EmailCode.java) and [themes](themes/nexusbank/) belong to the backend. The authenticator is a Keycloak plugin with an independent Maven build. It loads inside the provider process. The five Spring applications keep their own classpaths. Infrastructure owns [container wiring](../../infrastructure/compose.identity.yml) and the disposable test.

## Customer MFA

After password verification, enter the email code and choose authenticator setup. Keycloak presents the QR, verifies the first app code and issues ten recovery codes. Store them privately in order. Subsequent logins ask for the app code. Use that code to replace the entire recovery set or explicitly switch back to email. The latter removes both app and recovery credentials.

For a lost app, use the requested unused recovery code. Keycloak consumes it and requires a replacement app and fresh codes. If setup stops after device removal, restart with another unused code or branch assistance. See [Keycloak recovery codes](https://www.keycloak.org/docs/latest/server_admin/#recovery-codes).

For simulated branch assistance, the customer enters their password and shows the reference on the authenticator page in person. After independent identity verification, the trusted local operator uses [Approve-BranchRecovery.ps1](Approve-BranchRecovery.ps1) with -CustomerSubject (the verified customers realm user UUID), -BranchReference (the displayed UUID) and -IdentityVerified. Never accept the subject from the claimant. The command writes one five-minute approval in the local Compose Redis. The customer selects Use branch approval in that same tab. Consumption deletes the approval and forces fresh setup. A lost approval requires fresh verification. Restrict Docker and Redis access to trusted operators. This local bridge cannot verify staff permissions or replace the planned service request and audit workflow.

Compose enables recovery codes. Existing imported realms are skipped on restart. Before use, check that Configure OTP and Recovery Authentication Codes are enabled required actions, TOTP reuse is off and the nexus-security listener is configured as in the realm file. Preserve existing data. Keep unmanaged user attributes inaccessible to customers.

## Employee activation

Before inviting staff, check the employees realm OTP policy against the import file. Use TOTP, HmacSHA1, six digits, a 30-second period, a look-ahead window of one and no code reuse. An incomplete import can leave a zero period and cause division by zero during mobile setup. Correct the live policy through Keycloak administration. Restarting skips existing realms. Refresh the setup page and scan the current QR code after correcting the policy.

The separate [employees realm](realms/employees-realm.json) uses a confidential client, staff theme and mandatory TOTP. No employee registration or customer recovery flow is exposed. The local Compose setup now needs EMPLOYEE_CLIENT_SECRET in addition to CUSTOMER_CLIENT_SECRET. The existing set-service-passwords.ps1 script fills missing local values. Minimal Compose defaults to the employee preview on port 4201. The [full local helper](../../docs/docker-setup.md#authenticated-local-portals) connects both gateways and includes separate local bootstrap instructions. For the integrated flow use the employee Gateway in place of that preview on the registered origin. A running Keycloak container alone does not connect the Angular preview.

1. Use synthetic records only. Until staffing and verification workflows exist, a trusted database operator supplies approved organization.employees rows with UUID, approval_id, work email, role_code, branch_id and employment status. BO, TELLER and BM require an assigned branch. OM, RISK_ANALYST and AUDITOR are head-office roles. Read the generated employee_number from Core Banking.
2. Set EMPLOYEE_ISSUER to the Keycloak URL ending in /realms/employees. Supply a short-lived staff realm admin bearer token with user management privileges through STAFF_ADMIN_TOKEN privately to Core Banking only. Refresh it before administrative operations. Local Compose does not create this operator or token.
3. Run Core Banking once with the staff-admin Spring profile, normal database settings, STAFF_ID (employee UUID), STAFF_APPROVAL_ID and a new STAFF_REQUEST_ID UUID. The same request is a retry. A different request for a pending activation deletes the old pending Keycloak subject and provisions a new one, preserving the Core employee number. Never reissue for an active employee. PostgreSQL cannot roll back remote admin calls. After an interrupted operation reconcile the subject, credentials and invitation before retrying.
4. Use the employee Spring profile on Core Banking and a separate Gateway instance. Configure the Gateway with EMPLOYEE_ISSUER, EMPLOYEE_CLIENT_SECRET, EMPLOYEE_ORIGIN, EMPLOYEE_STATIC (file URI to the compiled employee browser directory with trailing slash), CORE_SERVICE_URL and the Redis host and port. Keep the customer identity profile separate.
5. Complete the Mailpit invitation within 24 hours, verify email, set a password and enroll an authenticator. Open the employee Gateway root and use employee number or email, password and a fresh app code. The first authorized /api/v1/me consumes the invitation. A newer completed login replaces the previous session at Core. The staff dashboard shows role and branch.
6. For lost devices the trusted operator records an independently verified organization.employee_recoveries row with UUID, employee_id, unique verification_reference and reason. The responsible manager checks the request independently and enters its UUID in the dashboard. A same-branch BM can approve BO or TELLER. Other staff require a different OM. Approval ends Keycloak sessions, removes old factors and sends a fresh setup link. Expired recovery or partial provider failure requires operator reconciliation. No automatic mail retry, request queue or replacement notification is included.

At E02 verification exercise both login identifiers, abandoned setup, expiry, old and replayed links, parallel sessions, employment suspension and approved recovery against disposable data. Confirm that old sessions and devices fail and new enrollment is mandatory. The local policy and simulated provider tests alone cannot establish these behaviors.

## Portal sessions

With the identity or employee Gateway profile, open Security settings on the signed-in /access page. The ordinary Angular previews stay independent. Each owner service stores successful portal admissions by issuer, subject and provider session. The [shared implementation](../libraries/common-security/src/main/java/tech/harishr/nexusbank/common/security/PortalSessions.java) returns random references. A customer can keep three sessions and an employee one. A newer admission replaces the oldest excess session. Replacement and revocation block the next protected request even if the browser retains its cookie.

The Gateway refreshes short-lived tokens server-side. Active requests extend the 15-minute idle deadline up to eight hours. Tabs check the stored deadline every 30 seconds without extending it. The warning starts in the last minute. Continue session cannot extend the absolute deadline. Sign-out broadcasts a same-origin signal and ends the current Gateway session. Other browsers see revocation on the next request or status check. The history view pages through 30 days of successful admissions. Recent denied sign-ins and password-change invalidation are described below. Revocation currently blocks portal access while Keycloak sessions and remote Redis entries may remain until expiry.

At E02 verification open two tabs and a separate browser profile. Revoke the separate session, retry its protected API and check that both original tabs still work. Sign out in one tab and check the other clears. Repeat for replacement, role changes, idle and maximum deadlines, token refresh and an unavailable owner service. Check the provider sessions separately.

## Login protection and recovery

Both realms use the [Keycloak reset flow](https://www.keycloak.org/docs/latest/server_admin/#_forgot-password) with the current second factor. Choose Forgot password on the hosted login page. The response is generic. The emailed link is single-use and valid for 15 minutes. Staff still need TOTP. Customers need their selected email challenge or app code. Lost authenticators follow the separate recovery procedure. A password change removes provider sessions and triggers a security email. Owner services check Keycloak UserInfo before granting access. A stale browser session is invalidated on a 401 response. Old database entries may remain visible until their idle deadline.

Simulation defaults use fixed Redis windows. Login permits 10 submissions per normalized identifier and 60 per source in five minutes. Reset permits three per identifier and 15 per source in 15 minutes. Redis unavailability blocks new attempts. Keycloak applies temporary lockout after five failures with a one-minute increment, a 15-minute ceiling and a 30-minute failure reset. Very rapid retries can incur a one-minute wait. No banking status changes. The local [password blocklist](password-blacklists/nexusbank.txt) is a small sample. A maintained compromised-password dataset remains outstanding.

The [listener](providers/email-otp/src/main/java/tech/harishr/identity/SecurityEvents.java) sends mail on a new source address, temporary lockout and password change. Redis remembers each subject and hashed source address for 30 days. Local Docker networking may collapse distinct clients onto one source. Mailpit is the only intended recipient system. Failed mail delivery has no durable retry yet.

The raw user event recorder is disabled deliberately. The listener writes selected outcomes to Keycloak's event store using a fresh event containing only the event ID, time, realm ID, available user ID, event type and a generic denial marker. Keep admin event representations disabled. A UserInfo mapper returns the latest 30 attributed login denials from the past 30 days for the authenticated subject. Unknown identifiers are never matched to a person for display.

Existing realm imports are skipped on startup. Apply flow, listener, mapper and policy changes together in a fresh disposable environment before updating any persistent realm. At E02 verification check generic reset responses, Redis loss, lockout and unlock, alert deduplication, wrong MFA, replay, expiry, previous sessions, both account types and audit field isolation.

## Payment verification

The customer Gateway, Customer Service and Core Banking use the Spring identity profile. Set CORE_SERVICE_URL on the Gateway and CUSTOMER_SERVICE_URL on Core. Core needs CUSTOMER_ISSUER, REDIS_HOST, REDIS_PORT, MAILPIT_HOST and MAILPIT_SMTP_PORT. Use a fresh disposable customer realm with the Core audience. The [isolated scenario](../../infrastructure/tests/identityTest.mjs) supplies these settings and synthetic pending instructions. The ordinary Compose preview does not enable this flow.

On the authenticated customer dashboard choose Transfer or Register beneficiary and enter an existing pending instruction UUID. The payment workflow will supply this reference in a later epic. The browser cannot create an eligible instruction or select its owner, email, amount or destination. Core resolves the signed-in customer through Customer Service, locks the [pending record](../core-banking-service/src/main/resources/db/migration/payments/V006__transaction_verification.sql) and emails a six-digit code with the amount when applicable and the destination suffix.

The three-minute lifetime covers verification and consumption. Allow five attempts per code, 30 seconds between sends and three sends per customer per rolling five minutes. A successful resend returns a new challenge ID. The old ID stops working. A missing Redis verifier fails closed. An interrupted send may spend a rate-limit slot. Verification never posts funds. Future execution must call [PaymentAuthorizations.consume](../core-banking-service/src/main/java/tech/harishr/nexusbank/core/verification/PaymentAuthorizations.java) in the posting transaction, recheck business rules and use the locked instruction. Updating it before consumption invalidates the proof.

## Local verification

Use a stopped development stack, Java 25, Maven, Windows PowerShell, Docker with Linux containers, Node 24 and the installed frontend dependencies. From the repository root, build the provider, verify the Spring services against temporary PostgreSQL, build the Customer Portal and then run the isolated login flow.

~~~powershell
mvn.cmd -B -ntp -f backend/keycloak/providers/email-otp/pom.xml clean package
powershell.exe -NoProfile -ExecutionPolicy Bypass -File infrastructure/verify-backend.ps1
Push-Location frontend
npm.cmd run build -- customer-portal
Pop-Location
powershell.exe -NoProfile -ExecutionPolicy Bypass -File infrastructure/tests/identityTest.ps1
~~~

Stop at a failed step. The last command consumes those build outputs and creates a new project with PostgreSQL, Keycloak, Redis and Mailpit. Published ports use loopback. Synthetic subjects and temporary passwords are generated for this run. The fixture stays in the ignored provider target directory until teardown. Allow several minutes for Keycloak schema creation. The harness follows real HTTP redirects, reads synthetic mail and removes the temporary project in a finally block. No external SMTP, real identity or existing database is needed.

## Boundaries

- The customer portal uses the Gateway's identity profile at /access. The Gateway serves the compiled Angular assets and accepts only its configured OAuth callback. The normal Nginx preview, employee portal and Jenkins deployments do not enable the profile.
- Keycloak requires a verified email and password. For the default email challenge, Redis applies a five-minute lifetime, five attempts, 30 seconds between sends and three sends per rolling five minutes. One active challenge is bound to the login tab. A new send replaces the old challenge.
- The Gateway uses an HTTP-only session cookie and server-side Redis storage. The customer access token travels only to Customer Service. The service verifies the issuer and audience and looks up the issuer and subject in its own database. A role, email or caller-supplied customer ID cannot select a banking record.
- The sample banking endpoint checks the current permission on each request. An applicant can see an application landing page. No account or KYC data is created by sign-in.
- This is a local development setup. It uses HTTP on loopback and a private mail sink. Do not publish it or reuse generated test users. Real SMTP, HTTPS ingress, comprehensive compromised-password screening, customer registration and customer activation require separate work.

The [Keycloak developer guide](https://www.keycloak.org/docs/latest/server_development/index.html) covers provider packaging. Keycloak reports the authenticator SPI as internal. Keep the server image and provider API versions aligned and repeat the full test before upgrading.
