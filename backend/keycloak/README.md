# Customer identity

The [realm](realms/customers-realm.json), [email authenticator](providers/email-otp/src/main/java/tech/harishr/identity/EmailCode.java) and [themes](themes/nexusbank/) belong to the backend. The authenticator is a Keycloak plugin with an independent Maven build. It loads inside the provider process. The five Spring applications keep their own classpaths. Infrastructure owns [container wiring](../../infrastructure/compose.identity.yml) and the disposable test.

## Customer MFA

After password verification, enter the email code and choose authenticator setup. Keycloak presents the QR, verifies the first app code and issues ten recovery codes. Store them privately in order. Subsequent logins ask for the app code. Use that code to replace the entire recovery set or explicitly switch back to email. The latter removes both app and recovery credentials.

For a lost app, use the requested unused recovery code. Keycloak consumes it and requires a replacement app and fresh codes. If setup stops after device removal, restart with another unused code or branch assistance. See [Keycloak recovery codes](https://www.keycloak.org/docs/latest/server_admin/#recovery-codes).

For simulated branch assistance, the customer enters their password and shows the reference on the authenticator page in person. After independent identity verification, the trusted local operator uses [Approve-BranchRecovery.ps1](Approve-BranchRecovery.ps1) with -CustomerSubject (the verified customers realm user UUID), -BranchReference (the displayed UUID) and -IdentityVerified. Never accept the subject from the claimant. The command writes one five-minute approval in the local Compose Redis. The customer selects Use branch approval in that same tab. Consumption deletes the approval and forces fresh setup. A lost approval requires fresh verification. Restrict Docker and Redis access to trusted operators. This local bridge cannot verify staff permissions or replace the planned service request and audit workflow.

Compose enables recovery codes. Existing imported realms are skipped on restart. Before use, check that Configure OTP and Recovery Authentication Codes are enabled required actions, TOTP reuse is off and events are enabled as in the realm file. Preserve existing data. Keep unmanaged user attributes inaccessible to customers.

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
- This is a local development realm. It uses HTTP on loopback and a private mail sink. Do not publish it or reuse generated test users. Real SMTP, HTTPS ingress, compromised-password screening, account registration, activation and full session lifecycle controls require separate work. The current logout ends the local BFF session. Access-token expiry can require another login.

The [Keycloak developer guide](https://www.keycloak.org/docs/latest/server_development/index.html) covers provider packaging. Keycloak reports the authenticator SPI as internal. Keep the server image and provider API versions aligned and repeat the full test before upgrading.
