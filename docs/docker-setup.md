# Run NexusBank with Docker Compose

Local development supports both Angular portals and five Spring services. Plain Compose starts the portals, Core Banking and PostgreSQL with one-shot provisioning. For a smaller run see [selective startup](#selective-startup).

The [customer sign-in test](../backend/keycloak/README.md) adds Redis, Mailpit and Keycloak to a disposable database project. The identity overlay depends on that project and its generated settings. Do not run it against existing volumes.

## Check Docker access

Use Windows PowerShell on the development host. The Windows Docker CLI connects to Docker Engine for Linux containers. Docker Desktop can provide this engine. The Windows workflow does not require a Docker CLI in the default WSL distribution.

```powershell
Get-Command docker
docker context show
docker version --format '{{.Server.Version}} ({{.Server.Os}})'
docker compose version
```

Expect a Windows executable, the intended context, an Engine version with `linux` and a Compose version. Check the context before starting any resources. A missing command means the shell cannot find the CLI. A server connection error means the CLI is available but cannot reach the selected engine.

A restricted Codex shell previously failed to find docker.exe even though host PowerShell could reach the engine. For authorized setup or testing, repeat these checks in the host PowerShell session with the required permission before suggesting a reinstall, changing Docker contexts or enabling WSL integration. The first image build needs network access to download dependencies.

## First run

After checking Docker, start at the repository root in PowerShell and create the local settings file if missing.

```powershell
Set-Location infrastructure
if (!(Test-Path .env)) { Copy-Item .env.example .env }
```

Set an administrator password in `.env` for a fresh installation. The helper below generates missing role passwords. For an existing volume, retain the original `POSTGRES_DB`, `POSTGRES_USER` and `POSTGRES_PASSWORD` and let the helper add the nine new entries from [.env.example](../infrastructure/.env.example). Keep secrets out of Git. The one-shot `provision` container connects to the same PostgreSQL server on startup, creates missing [service databases](backend-setup.md#database-ownership) and reapplies the configured role passwords. Exit code zero is expected. Core Banking waits for it to finish.

Run all remaining commands from `infrastructure/`.

```powershell
.\set-service-passwords.ps1 -Path .env
docker compose config --quiet
# For a fresh realm follow the authenticated local setup below first.
.\local.ps1 -Build
```

The first build can take several minutes. PostgreSQL should become healthy before the backend starts. Allow Spring Boot a few more seconds to finish startup.

## Selective startup

From `infrastructure/`, use [local.ps1](../infrastructure/local.ps1) with the local `.env` prepared above. The helper uses the default project name `infrastructure` and its existing PostgreSQL volume. It runs Compose operations with a parallelism limit of one and waits for health checks. These examples are separate choices.

| Command | What starts on a stopped stack |
|---|---|
| `.\local.ps1 -Build` | Default authenticated portals, Core, Customer Service, both gateways and identity dependencies |
| `.\local.ps1 -Profile infra` | PostgreSQL alone |
| `.\local.ps1 -Profile minimal -Build` | Rebuild Core and both portals, then start them with PostgreSQL and provisioning |
| `.\local.ps1 -Profile frontend` | Same selection as minimal because Nginx depends on Core |
| `.\local.ps1 -Profile banking` | Core, Customer Service, Gateway and database prerequisites |
| `.\local.ps1 -Profile payments,communications` | Payment Simulator, Notification Service and database prerequisites |
| `.\local.ps1 -Service api-gateway` | Gateway alone, without PostgreSQL |
| `.\local.ps1 -Service customer-service,backend` | Customer Service, Core and database prerequisites |
| `.\local.ps1 -Profile identity -Build` | Keycloak, Redis, Mailpit and PostgreSQL with provisioning |
| `.\local.ps1 -Profile full -Build` | All five Java applications, both portals and the identity stack |
| `.\local.ps1 -Down` | Remove this local project's containers and network, retaining the volume |

Before the first local run, use `.\set-service-passwords.ps1 -Path .env` to fill missing values including CUSTOMER_CLIENT_SECRET. Keep the secret with the local PostgreSQL volume. Keycloak imports the realm on first startup and skips existing realms. The provider builds inside Docker. Keycloak uses http://127.0.0.1:8090 and Mailpit uses http://127.0.0.1:8025 by default. Redis stays on the Compose network. The full helper selects [authenticated portals](#authenticated-local-portals). The default local helper starts authenticated portals. Explicit minimal retains preview routing.

The helper passes explicit service targets. Raw Compose profiles are additive. For example, `docker compose --profile payments up -d` includes the default stack, while `.\local.ps1 -Profile payments` requests only the simulator and its dependencies. Raw Compose supports banking, payments, communications, identity and full. Use `-Build` to rebuild selected applications after source changes.

Starting another selection leaves earlier services running. Use `-Down` before narrowing the selection or switching between host and container workflows. The helper targets the standard local project. If you use a custom Compose project name, keep managing it explicitly with Compose to avoid creating a second volume. Jenkins development and production projects use separate files and volumes.

### Run one service with an IDE

From `infrastructure/` with Java 25 available, run the following in a separate PowerShell session.

```powershell
.\local.ps1 -IdeService customer-service
```

The helper starts PostgreSQL on a Docker-assigned loopback port, runs provisioning, sets the selected service's database settings and JVM time zone (UTC) and builds its JAR with Maven and the shared library. It skips tests for startup. The Gateway requires no database. The helper refuses to duplicate a running service container. Use `backend` for Core Banking.

Attach the IDE's Java debugger to `127.0.0.1:5005`. Check `http://127.0.0.1:8082/actuator/health` for Customer Service. Host processes use the [standalone service ports](backend-setup.md), so keep 8080 free for a host Gateway. Stop Java with Ctrl+C and run `.\local.ps1 -Down` to stop PostgreSQL. The host service runs independently of Nginx. Portal traffic still targets containerized Core.

For a custom foreground launcher use `-Run { param($module) ... }`. The callback receives the Maven module name and inherits the temporary settings. The helper restores the original environment after the callback returns. Avoid printing environment variables or resolved Compose configuration.

## Verify the services

| Address | Expected result |
| --- | --- |
| [Customer portal](http://127.0.0.1:4200/) | CustomerPortal |
| [Employee portal](http://127.0.0.1:4201/) | EmployeePortal |
| [Backend health](http://127.0.0.1:8080/actuator/health) | Status UP |

Optional container ports default to 8085 for Gateway, 8082 for Customer, 8083 for Notification and 8084 for Payment Simulator. Change the `LOCAL_*` loopback ports in the local settings if needed. Internal service ports stay fixed.

One Nginx container serves both portals. It forwards requests under `/api/` to Spring Boot with the path intact. Use relative API URLs in Angular. The backend connects to PostgreSQL at `postgres:5432` on the Compose network.

## Test selective startup

From `infrastructure/`, run the checks separately.

```powershell
.\tests\localSelectionTest.ps1
.\tests\localTest.ps1
```

The first script simulates Docker. The second requires Docker, Java 25 and curl.exe on Windows. It generates an isolated project, credentials and loopback ports, checks both portal titles and verifies that Core returns the same correlation ID through both Nginx listeners. The missing test URL intentionally returns a 404 problem response.

The smoke test creates a synthetic row, recreates the stack with its volume retained and checks the row again after starting Core on the host. It uses the IDE callback with the JAR copied from the test image. The default Maven packaging command and debugger attachment are separate manual checks. Cleanup removes the test project, its volume, locally built test images and temporary JAR.

## Build independent service images

The [backend Dockerfile](../backend/Dockerfile) accepts a Maven module name as the SERVICE build argument. Local Compose defaults to Core Banking. The five applications share a BuildKit Maven cache. The initial build downloads dependencies. Jenkins selects the `verified` target with an explicit `SERVICE` after Maven verification. This copies the tested JAR from the module target directory and skips the Maven builder stage. Both paths share the same Java runtime layers.

From `infrastructure/`, build one image or run the [five-image smoke test](../infrastructure/test-backend-images.ps1).

```powershell
docker build --build-arg SERVICE=customer-service -t nexusbank/customer-service:local ../backend
.\test-backend-images.ps1
```

The smoke test builds the images sequentially, starts disposable PostgreSQL and runs each service separately on a random loopback host port. It checks the production profile's health endpoint and cleans up its own containers and test volume. Images remain local. To retest those same images without rebuilding, use `-SkipBuild`. Local Compose maps host port 8080 to Core Banking on container port 8081. [Jenkins deployment modes](jenkins.md#choosing-a-deployment-mode) use a separate Compose file. Individual images use the [standalone ports](backend-setup.md).

To inspect the database from PowerShell, run the following and use `\q` to exit.

```powershell
docker compose exec postgres sh -c 'psql -U "$POSTGRES_USER" -d nexusbank_core'
```

## Everyday commands

These commands use the local `compose.yml` and `.env`. Leave those settings unchanged for Jenkins. The [Jenkins deployment guide](jenkins.md) explains how to create `.env.dev` and check `.env.prod`. Both deployments use `compose.prod.yml` with separate project names and database volumes. Jenkins uses `compose.test.yml` only for disposable backend test databases.

```powershell
# Follow startup logs. Ctrl+C stops following the logs.
docker compose logs -f backend

# Rebuild after changing source code or Dockerfiles
docker compose up --build -d

# Remove containers and keep the database volume
docker compose --profile full down

# Start again using existing images
docker compose up -d
```

## Troubleshooting

- If a port is busy, stop the local process using 4200, 4201 or 8080 and retry startup.
- If the backend stays unavailable, inspect `docker compose logs --tail 100 backend postgres`. PostgreSQL initializes credentials only on an empty volume. Changing `.env` alone cannot change the existing administrator password. Restore the original settings or update the database role and configuration together.
- The named volume `postgres_data` survives shutdown. **Running `docker compose down -v` deletes the database volume and its data.** Only use it for a deliberate reset of disposable local data.


## Authenticated local portals

Use `.\local.ps1 -Build` for the authenticated local application on an existing installation. Bare `docker compose up --build -d` also loads the authenticated override. Only use `.\local.ps1 -Profile minimal` for the preview. For new installations follow the bootstrap procedure below. Open the customer portal at http://127.0.0.1:4200/ and the staff portal at http://127.0.0.1:4201/. Use the configured ports if customized.

### Existing local realm upgrade

Keycloak skips existing realms on import. Rebuild the provider before enabling the new password policy. In an operator session with the original local administrator environment already available, run `node .\bootstrap-local.mjs --sync-policies` to align both realms' OTP settings and enable offline password screening. This explicit command exits before account provisioning. It refuses to overwrite a custom password policy. It preserves users and does not rotate passwords. Remove the administrator environment after use. See the [verification guide](05-delivery/portal-verification.md).

Run from infrastructure in Windows PowerShell with Node installed. The default and full profiles layer [compose.override.yml](../infrastructure/compose.override.yml) over local Compose. Nginx serves Angular assets and routes login, callbacks, access and API calls to two Gateway processes with distinct cookies and Redis namespaces. Both processes share the frontend network namespace so the loopback issuer resolves through Nginx inside Docker. Core validates customer payment requests separately from staff requests. Plain Compose loads this override automatically. Jenkins uses a separate deployment file. Stop a running preview with `.\local.ps1 -Down` before switching modes. This retains volumes.

For a **fresh local Keycloak database**, choose a private local administrator password at the prompt below. Keycloak creates the temporary master administrator local-bootstrap on first initialization. Keep the password in a password manager. On an existing volume use the existing master administrator and set `$env:LOCAL_BOOTSTRAP_USERNAME` to its username first. Startup skips existing realms. A missing administrator or stale realm needs operator reconciliation before setup. Never erase an existing volume to retry.

After preparing the local service passwords as described above, run the following in the same PowerShell session. The first command prompts without echo. The full build starts both portals and their dependencies. The Node command explicitly provisions synthetic accounts via the local Keycloak Admin API and the two service migrator roles.

```powershell
$env:LOCAL_BOOTSTRAP_PASSWORD = [Net.NetworkCredential]::new('', (Read-Host 'Local Keycloak administrator password' -AsSecureString)).Password
try {
    .\local.ps1 -Profile full -Build
    node .\bootstrap-local.mjs
    if ($LASTEXITCODE) { throw 'Local bootstrap failed' }
} finally {
    Remove-Item Env:LOCAL_BOOTSTRAP_PASSWORD -ErrorAction SilentlyContinue
}
```

Use only a private local machine. The bootstrap password is visible to local Docker administrators through container configuration. On subsequent starts omit the password and recreate the Keycloak container through the full helper to clear that environment setting. Keep the issuer port stable. The internal proxy reserves the Keycloak port in the frontend namespace, so avoid 4200, 4201, 8180 and 8181 for that port.

1. Open [Mailpit](http://127.0.0.1:8025) and complete each activation in its own browser profile. Choose distinct passwords of at least 15 characters. Enroll a separate authenticator for each manager.
2. Sign in at the [employee portal](http://127.0.0.1:4201/) with `om1@example.invalid` and `om2@example.invalid` separately. Complete TOTP and the first sign-in within 24 hours. Expect different employee numbers, head office and Operations Manager permissions. Branch screens follow in US03-02.
3. Sign in at the [customer portal](http://127.0.0.1:4200/) with `customer@example.invalid` and the emailed code. Confirm the customer has no staff actions. Use 127.0.0.1 throughout for OIDC redirects.
4. Repeat the Node command with the local administrator environment restored. Existing subjects must retain employee numbers, enrollment and status. No additional appointments or activation messages should appear. Use `--resend` only for undelivered, unverified invitations inside the original 24-hour window. It does not extend the Core deadline.

The [Core migration](../backend/core-banking-service/src/main/resources/db/migration/organization/V007__initial_managers.sql) installs an operator-only function. The explicit invocation binds two trusted employee subjects atomically. A first successful staff login consumes the invitation. The customer fixture runs independently in Customer Service. Neither application startup nor the migration creates sample users.

If interrupted between creating Keycloak users and binding them, review their realm, email and UUID in the local admin console. For a verified orphan only, set the corresponding session environment variable `LOCAL_RESUME_SUBJECT_1`, `LOCAL_RESUME_SUBJECT_2` or `LOCAL_RESUME_SUBJECT_3` (customer) to that UUID for the retry and clear it afterward. A recorded binding always takes precedence. Mismatched or expired accounts need operator review. Do not replace existing subjects.

For later verification, [bootstrapManagers.sql](../infrastructure/tests/bootstrapManagers.sql) runs as core_migrator against an empty disposable migrated Core database and rolls back. Check simultaneous invocations separately, then exercise both portals, cross-realm denial and volume reuse. These checks are pending.

### Optional Branch Manager

For US03-02 use `node .\bootstrap-local.mjs --manager` in place of the default Node command above with the local administrator environment set. The extra synthetic identity is `bm@example.invalid` (recovery slot 4). It has a fixed local fixture appointment reference, no branch and no production privileges. This fixture is separate from the future staff approval workflow. Repeating it preserves the current assignment.

Activate through Mailpit, enroll TOTP and sign in once as the BM. In a separate browser profile, sign in as an OM. Create a retail branch with a six-digit postal code, select the active BM by employee number, provide a reason and appoint them. Activate the branch. Sign in again as the BM after appointment because changing an assignment invalidates previous access. Use the BM dashboard to request closure and the OM dashboard to decide and review handover. Keep examples synthetic. These browser steps await verification.

### Staff invitations in the local environment

For US03-03 the full helper can pass a dedicated `STAFF_CLIENT_SECRET` to Core. Set it in the current PowerShell session before running the [full setup](#authenticated-local-portals). Use a new, privately stored random value of at least 32 characters, separate from both portal secrets. Reuse that same value when recreating the backend. The prompt below reads it without echo.

```powershell
$env:STAFF_CLIENT_SECRET = [Net.NetworkCredential]::new('', (Read-Host 'Local staff provisioner secret' -AsSecureString)).Password
```

With the local administrator environment set as above, run `node .\bootstrap-local.mjs --manager --staff` in place of the default Node command. This explicit local setup creates a confidential service account in the employees realm with the realm-management manage-users role. It disables browser and password grants for that client. The helper stops on a conflicting existing client. It never rotates the secret. Clear both process variables after setup. The service account can manage realm users and must stay private. Use only disposable synthetic identities and the local developer environment. The frontend receives neither credential.

1. Sign in as an appointed BM at an active or draft branch. Choose **Staff appointments**, then **New appointment**. Submit a BO or TELLER with a unique example.invalid email.
2. In a separate browser profile sign in as an OM, open **Approvals**, inspect the pending appointment and choose **Claim review**. Approve it or reject with a reason. Refresh the staff directory to see the result. An approval creates one employee and assignment, then triggers delivery. An approved record without an identity offers **Retry invitation**. Reconcile unexpected or already activated Keycloak accounts manually.
3. Use Mailpit to complete email verification, password setup and authenticator enrollment within 24 hours. Sign in on the employee portal. Refresh staff as the OM to check activation. A BM from another branch should see neither this request nor the new employee.
4. Try a reasoned suspension and verify the previous session cannot perform another operation. Reinstate with a fresh login. Use only disposable staff to check resignation and termination. Neither is reversible through this workflow.

### Restart with a saved local staff secret

For the Windows setup that already has a DPAPI-encrypted `local-setup.clixml` and an initialized administrator, use the same Windows account and machine. From infrastructure, the following restores only the staff client secret for the full startup command. It keeps existing volumes and skips administrator creation. Do not copy the file into the repo.

```powershell
$setup = Import-Clixml -LiteralPath "$env:LOCALAPPDATA\NexusBank\local-setup.clixml"
$previous = $env:STAFF_CLIENT_SECRET
try {
    $env:STAFF_CLIENT_SECRET = [Net.NetworkCredential]::new('', $setup.Staff).Password
    .\local.ps1 -Profile full
} finally {
    $env:STAFF_CLIENT_SECRET = $previous
    Remove-Variable setup
}
```

Activate each synthetic account from Mailpit in a separate browser profile. Complete the first employee sign-in within 24 hours. Use the employee portal to appoint the activated BM, then sign in again as that BM to pick up branch access.
