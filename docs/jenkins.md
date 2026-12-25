# NexusBank Jenkins pipelines

A successful build of `main` can deploy to production after approval. Every other branch, including `development`, feature, fix and infrastructure branches, deploys automatically to **one shared development environment**. Each successful deployment replaces the previous version there. Separate pull request and tag jobs are excluded. A branch with an open pull request still deploys through its branch job.

## Configure two Jenkins jobs

Replace the old `infrastructure/Jenkinsfile` script path. Both new files load [ci.groovy](../infrastructure/ci.groovy) from the checked-out revision. Make sure the branch contains the new files before enabling its job.

| Setting | Production | Development |
| --- | --- | --- |
| Job name | nexusbank-production | nexusbank-development |
| Job type | Pipeline from SCM (Git) | Multibranch Pipeline |
| Script path | [infrastructure/Jenkinsfile.prod](../infrastructure/Jenkinsfile.prod) | [infrastructure/Jenkinsfile.dev](../infrastructure/Jenkinsfile.dev) |
| Branch selection | `*/main` only | Discover all branches and filter by regex `^(?!main$).+` |
| Approval | Manual, within 15 minutes | Automatic |
| Compose project | nexusbank-prod | nexusbank-dev |
| Customer portal | http://127.0.0.1:4300/ | http://127.0.0.1:4400/ |
| Employee portal | http://127.0.0.1:4301/ | http://127.0.0.1:4401/ |

1. Point both jobs at the same repository. Use the default Git remote name `origin`. The production job checks the branch, so the job name can change.
2. In the development branch source, include branches that also have pull requests. Disable tag and pull request discovery. Configure a webhook or periodic multibranch scan to pick up new branches. Run **Scan Multibranch Pipeline Now** once. Each existing job polls for changes every two minutes.
3. Install Pipeline, Git, Pipeline Input Step, Credentials Binding, JUnit, Lockable Resources and Mailer. Configure the development lock named `nexusbank-development` or let Jenkins create it on first use.
4. On a single Windows host, ensure the node is online, has an executor and accepts jobs without a label. Both pipelines use `agent any` and check for Windows before checkout. Install Git, JDK 25, Node 24 with npm and Docker with Linux containers and Compose v2. Check access as the Jenkins service account. The portal URLs above are local to the selected host.

   **Multiple nodes:** Before enabling deployment, replace `agent any` in each Jenkinsfile with a label targeting its intended Windows Docker host, such as `agent { label 'nexusbank-dev' }`. Assign that exact label to the corresponding node. A missing label leaves the build queued.
5. Add a username/password credential named `dockerhub-credentials` with Docker Hub username and access token with write access to all seven repositories listed below. The deployment host must be able to pull after the build logs out. For private repositories configure independent read access on the host.
6. For email, configure Jenkins SMTP and set `NEXUSBANK_NOTIFY` to the recipient address. Leave it unset to skip email.

Only run trusted repository branches with publishing credentials. A branch controls its own Jenkinsfile. Isolate production agents, credentials and environment files from development jobs using Jenkins permissions and agent restrictions. Restrict production approval to authorized users. Use dedicated Jenkins workspaces because both jobs clear them.

## Environment files

**Keep the local Docker `.env` unchanged.** Jenkins needs one file per deployment environment outside the Jenkins workspace. The default directory is `C:\All\Projects\nexusbank\infrastructure`. Set `NEXUSBANK_CONFIG_DIR` in Jenkins to use another directory on the agent. Put the appropriate file on each host.

From the repository root in PowerShell, run the following on the deployment host. Adjust the destination if needed. The commands preserve existing files.

```powershell
$config = 'C:\All\Projects\nexusbank\infrastructure'
New-Item -ItemType Directory -Force -Path $config | Out-Null
foreach ($name in 'dev', 'prod') {
    $file = Join-Path $config ".env.$name"
    if (!(Test-Path -LiteralPath $file)) {
        Copy-Item "infrastructure/.env.$name.example" $file
    }
}
```

| File | Template | Used for |
| --- | --- | --- |
| `.env.dev` | [.env.dev.example](../infrastructure/.env.dev.example) | Shared development database |
| `.env.prod` | [.env.prod.example](../infrastructure/.env.prod.example) | Production database |

Set `POSTGRES_DB`, `POSTGRES_USER` and a nonempty `POSTGRES_PASSWORD` in each file. Add all nine service role password entries from the matching template before deploying this revision. Use distinct secrets per role and environment. Keep existing production values if the database is already initialized. Editing a file alone does not change credentials in an existing PostgreSQL volume. Keep actual files out of Git.

From the same PowerShell session, populate missing service passwords once per environment. Keep administrator credentials unchanged. The helper skips existing nonempty entries and prints only a count.

```powershell
.\infrastructure\set-service-passwords.ps1 -Path (Join-Path $config '.env.dev')
.\infrastructure\set-service-passwords.ps1 -Path (Join-Path $config '.env.prod')
```

Jenkins supplies `IMAGE_TAG` from Git. An existing blank `IMAGE_TAG=` line can stay. The deployment script supplies the Spring profile and ports. Both jobs use [compose.prod.yml](../infrastructure/compose.prod.yml) with distinct networks and database volumes. Local Docker and the test database use separate Compose files.

## What happens during a build

| Stage | What Jenkins does | What it achieves |
| --- | --- | --- |
| Checkout | Clears the workspace, checks out the revision and verifies the branch against the job. Uses the first 12 commit characters as the image tag. | Stops a misrouted build before publishing and ties all seven images to one revision. |
| Backend Tests | Starts an isolated PostgreSQL 17 container on a random loopback port. Runs [verification](../infrastructure/verify-backend.ps1) with disposable credentials, restarts PostgreSQL, checks database isolation and removes the test cluster. | Checks Spring startup, Flyway and schema validation against a fresh database without touching deployed data. |
| Frontend Tests | Runs npm ci and both Angular test suites in parallel with the backend stage. | Checks both portals against the locked dependencies. Jenkins publishes JUnit results and archives Vitest and JaCoCo coverage for review. |
| Dependency Scan | Trivy checks repository dependencies for known vulnerabilities. | Development reports HIGH and CRITICAL findings. Production blocks on either severity. |
| Build Images | Builds seven images in batches with `docker build --pull`. BuildKit packages each verified Maven JAR. Both portals share one image. | Checks for updates to each base image tag before packaging the tested revision. |
| Image Scan | Trivy checks each distinct local image, including OS packages. | Production blocks on HIGH or CRITICAL findings. Scanner errors fail either job. |
| Push Images | Logs in to Docker Hub, checks each local image ID against its scan and pushes all seven tags in batches and logs out. | Makes the same scanned images available for deployment without rebuilding. |
| Approve Production | Only the production job waits for confirmation of the displayed revision. | Rejection or timeout leaves production unchanged. The images have already been published. |
| Deploy and Smoke Test | Runs [deploy.ps1](../infrastructure/deploy.ps1). Development jobs take the shared lock through deployment, checks and any rollback. | Prevents overlapping changes to the shared development stack. The last successful rollout determines which branch is live. |
| Completion | Emails the result and build URL when configured, then clears the workspace. | Keeps test history and archived reports in Jenkins while removing local build files. |

Each branch job runs one build at a time. The overall timeout is 120 minutes, including approval and lock waits. Jenkins retains 20 builds and artifacts for five builds. Find failures under **Test Result** and coverage under **Build Artifacts**. Coverage is reported without a minimum threshold.

## Image publishing

Both jobs publish the same 12-character revision tag to these Docker Hub repositories.

- `harishr21/nexusbank-frontend`
- `harishr21/nexusbank-keycloak`
- `harishr21/nexusbank-api-gateway`
- `harishr21/nexusbank-core-banking-service`
- `harishr21/nexusbank-customer-service`
- `harishr21/nexusbank-notification-service`
- `harishr21/nexusbank-payment-simulator`

Enable BuildKit on the agent. Each job builds and pushes at most two images concurrently per stage. Set the Jenkins environment variable `NEXUSBANK_IMAGE_PARALLELISM=1` to serialize both stages on a memory-constrained host. Separate jobs can still overlap.

## Choosing a deployment mode

Both jobs default to `DEPLOY_MODE=full`. Use **Build with Parameters** and select `minimal` for a lighter run. The choice applies to that build. Both modes still test, scan and publish all seven images. Production approval shows the revision and mode.

| Component | Container port | Minimal | Full |
| --- | --- | --- | --- |
| PostgreSQL | 5432 | Yes | Yes |
| Core Banking (backend) | 8081 | Yes | Yes |
| Frontend | 4200 and 4201 | Yes | Yes |
| Customer Service | 8082 | | Yes |
| Notification Service | 8083 | | Yes |
| Payment Simulator | 8084 | | Yes |
| Customer and employee gateways | 8180 and 8181 | | Yes |
| Keycloak | 8080 | | Yes |
| Redis | 6379 | | Yes |
| Mailpit | 8025 and 1025 | | Yes |

Full deployment layers compose.override.yml and compose.hosted.yml over compose.prod.yml. Both gateways share the frontend network namespace. Jenkins checks the realm URL and password form on each portal before development provisioning. Minimal mode serves the preview and removes extra containers while retaining data volumes.

### First authenticated deployment

Grant the publishing credential access to the Keycloak repository. Use Node 24 on the agent. Run the password helper above on each private environment file before upgrading. It adds missing CUSTOMER_CLIENT_SECRET, EMPLOYEE_CLIENT_SECRET, STAFF_CLIENT_SECRET and DEPLOY_BOOTSTRAP_PASSWORD entries. Preserve these values with the database. Never print the resolved Compose configuration with real settings.

Full development uses Keycloak on 8490 and [Mailpit](http://127.0.0.1:8425/) on 8425. The first successful setup creates om1@testuser.com and om2@testuser.com as Operations Managers, bm@testuser.com as an unassigned Branch Manager and customer@testuser.com as an active customer. Open the invitations within 24 hours to set passwords and enroll staff authenticators. The local mail sink must remain isolated. No external mailbox is needed.

The development helper uses the deployment-bootstrap administrator and creates the staff invitation client. Subsequent runs reuse database-bound subjects and skip repeat invitations. If provisioning stops partway, check the existing subjects and delivery before retrying. A matching email alone cannot bind an administrator. Image rollback does not undo identity or database changes.

Production uses Keycloak on 8390 and Mailpit on 8325. The operator must provision the staff service client and initial managers explicitly. Jenkins never seeds production demo users. These are loopback portfolio environments using Keycloak development mode. Do not expose the ports publicly.

Run `node infrastructure/tests/developmentUsers.mjs` for simulated creation and replay checks.

Run `groovy infrastructure/tests/ciTest.groovy` from the repository root to check batching, scan reuse and publication with mocked Jenkins steps.

## Trivy scans

Both jobs run Trivy through Docker. No Windows Trivy installation or PATH change is needed. The agent must be able to mount the Jenkins workspace, pull the scanner image and download vulnerability databases. Check the image from the Jenkins agent with `docker run --rm aquasec/trivy:0.77.0 --version`.

Image scans run sequentially. Tags with the same image ID share one result within a build. Different JARs require separate image scans. [Trivy caches shared layer analysis](https://trivy.dev/docs/latest/target/container_image/) in the environment volume, so the common Java runtime can be reused. Every new build evaluates vulnerabilities again with the available database.

The dependency scan mounts the workspace read-only. The image scan exports one local image at a time to a temporary archive and removes the scan directory even on failure. Allow disk space for the largest image archive and the database cache. Workspace cleanup removes the archive and leaves the database cache intact.

Docker automatically creates a persistent volume per environment on the agent host, named `nexusbank-trivy-dev` or `nexusbank-trivy-prod`. The first build on each host and environment downloads the databases. Later builds reuse them until Trivy refreshes them. Both jobs require Lockable Resources. Each scan holds a Jenkins lock named after its volume so concurrent branches cannot update the same cache at once. To confirm the development cache exists, run `docker volume inspect nexusbank-trivy-dev` on the agent.

The filesystem scan has 30 minutes and uses two [parallel workers](https://github.com/aquasecurity/trivy/blob/v0.77.0/pkg/flag/scan_flags.go) on the shared agent. It includes all project POMs and the frontend lockfile. It skips Git metadata, the temporary dependency archive, caches, installed npm packages, coverage and Maven target folders including the shared libraries and Keycloak provider. Each image scan has 25 minutes, including any Java database download. The overall pipeline timeout remains 90 minutes.

Backend verification populates `%USERPROFILE%/.m2/repository` under the Jenkins service account. [The preparation script](../infrastructure/prepare-trivy-maven.ps1) archives cached POM and XML metadata once. The [pinned Alpine image](https://github.com/aquasecurity/trivy/blob/v0.77.0/Dockerfile) extracts this archive to `/root/.m2/repository` before scanning, avoiding repeated Docker reads from the Windows Maven cache. Jenkins removes the temporary directory even on failure. Trivy uses `--offline-scan` for dependency resolution and still downloads vulnerability database updates. Preparation, extraction and scanner errors fail either job.

If Maven Central returns HTTP 429, wait for the stated `Retry-After` interval before retrying. Maven verification can still require downloads. If Trivy reports unresolved dependencies, check the prepared POM count and whether the service account has the required POMs. Missing metadata can limit offline coverage.

If the console reports `context deadline exceeded`, check the last Trivy messages for database downloads or dependency resolution. A timeout fails the build because the scan did not finish. It does not establish that the named file is invalid.

If the console still shows a bare `trivy` command, check the Git revision Jenkins checked out. Rebuild the branch containing the updated `infrastructure/ci.groovy`.

## Backend test time zone

If Flyway reports `invalid value for parameter "TimeZone": "Asia/Calcutta"`, PostgreSQL rejected the time zone sent by the Java client during connection setup. The backend test step sets `-Duser.timezone=UTC` through `JAVA_TOOL_OPTIONS` so Maven and its test JVM use UTC. This setting applies only to that PowerShell step. No changes to Windows, PostgreSQL or the deployment environment files are required.

## Deployment checks and recovery

The script records the running mode, revision, Core repository and port before pulling the selected images. It stops if the running applications form a partial set or use different revisions. Compose checks readiness with a wait timeout of 900 seconds for full and 300 seconds for minimal. Jenkins checks both hosted forms in full mode or both preview titles in minimal mode and requests Actuator health from each selected Java application through the frontend container. Every response must report `UP`.

On failure the script attempts to restore the previous mode and revision, including the legacy Core repository and port when applicable. It repeats the checks and leaves the build failed even if recovery succeeds. Keep the previous images available. A first deployment, interrupted rollout or retry of the same configuration may require manual recovery.

Run `.\infrastructure\tests\deployTest.ps1` from the repository root to exercise both modes, failure handling and rollback with simulated Docker and HTTP responses.

Rollback covers application images only. Keep old images available, use backward-compatible database migrations and maintain backups. Never remove a deployment volume to fix an application rollout.
