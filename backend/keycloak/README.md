# Customer identity

The [realm](realms/customers-realm.json), [email authenticator](providers/email-otp/src/main/java/tech/harishr/identity/EmailCode.java) and [themes](themes/nexusbank/) belong to the backend. The authenticator is a Keycloak plugin with an independent Maven build. It loads inside the provider process. The five Spring applications keep their own classpaths. Infrastructure owns [container wiring](../../infrastructure/compose.identity.yml) and the disposable test.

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
- Keycloak requires a verified email, password and a six-digit email challenge. Redis applies a five-minute lifetime, five attempts, 30 seconds between sends and three sends per rolling five minutes. One active challenge is bound to the login tab. A new send replaces the old challenge.
- The Gateway uses an HTTP-only session cookie and server-side Redis storage. The customer access token travels only to Customer Service. The service verifies the issuer and audience and looks up the issuer and subject in its own database. A role, email or caller-supplied customer ID cannot select a banking record.
- The sample banking endpoint checks the current permission on each request. An applicant can see an application landing page. No account or KYC data is created by sign-in.
- This is a local development realm. It uses HTTP on loopback and a private mail sink. Do not publish it or reuse generated test users. Real SMTP, HTTPS ingress, compromised-password screening, account registration, activation and full session lifecycle controls require separate work. The current logout ends the local BFF session. Access-token expiry can require another login.

The [Keycloak developer guide](https://www.keycloak.org/docs/latest/server_development/index.html) covers provider packaging. Keycloak reports the authenticator SPI as internal. Keep the server image and provider API versions aligned and repeat the full test before upgrading.
