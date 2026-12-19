# Run NexusBank with Docker Compose

These instructions cover the current three-service stack. See the [local deployment design](03-architecture/local-deployment.md) for proposed profiles and the [validation plan](03-architecture/technology-validation.md) for future integration checks.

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
docker compose up --build -d
docker compose ps
```

The first build can take several minutes. PostgreSQL should become healthy before the backend starts. Allow Spring Boot a few more seconds to finish startup.

## Verify the services

| Address | Expected result |
| --- | --- |
| [Customer portal](http://127.0.0.1:4200/) | CustomerPortal |
| [Employee portal](http://127.0.0.1:4201/) | EmployeePortal |
| [Backend health](http://127.0.0.1:8080/actuator/health) | Status UP |

One Nginx container serves both portals. It forwards requests under `/api/` to Spring Boot with the path intact. Use relative API URLs in Angular. The backend connects to PostgreSQL at `postgres:5432` on the Compose network.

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
docker compose down

# Start again using existing images
docker compose up -d
```

## Troubleshooting

- If a port is busy, stop the local process using 4200, 4201 or 8080 and retry startup.
- If the backend stays unavailable, inspect `docker compose logs --tail 100 backend postgres`. PostgreSQL initializes credentials only on an empty volume. Changing `.env` alone cannot change the existing administrator password. Restore the original settings or update the database role and configuration together.
- The named volume `postgres_data` survives shutdown. **Running `docker compose down -v` deletes the database volume and its data.** Only use it for a deliberate reset of disposable local data.
