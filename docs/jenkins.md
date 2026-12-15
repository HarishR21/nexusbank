# NexusBank Jenkins setup

Use Pipeline from SCM with `infrastructure/Jenkinsfile`. Give the Windows deployment node the label `windows`. Use a dedicated Jenkins workspace because the pipeline clears it before checkout and after each build. Keep environment files outside that workspace.

Install Git, JDK 25, Node 24 with npm, Docker with Linux containers and Compose v2, and Trivy on the agent PATH. The Jenkins service account needs Docker access. Install Pipeline, Git, Credentials Binding, JUnit and Mailer. Configure SMTP and set `NEXUSBANK_NOTIFY` to a recipient address to enable build emails. Store the Docker Hub username and access token as the username/password credential `dockerhub-credentials`. The deployment host needs read access to both images after logout.

## Jobs

| Checkout | Job | Action after tests and scans |
| --- | --- | --- |
| development | One development job | Push and deploy on ports 4400 and 4401 |
| main | nexusbank-production | Push and wait up to 15 minutes for deployment approval on ports 4300 and 4301 |
| Other branches, PRs, tags and other main jobs | CI | Build and scan only |

Configure the production job to check out only main. Restrict approval and job configuration permissions in Jenkins. Use trusted jobs on the deployment host. Run untrusted changes on separate agents without deployment files or publishing credentials. Keep one job per deployment environment to avoid concurrent replacements.

Set `NEXUSBANK_CONFIG_DIR` to a directory on the deployment host. The default is `C:\All\Projects\nexusbank\infrastructure`. Copy `infrastructure/.env.prod.example` to both `.env.prod` and `.env.dev` there. Use different database names and passwords. Jenkins supplies IMAGE_TAG from the checked-out commit. Both environments use compose.prod.yml with separate project names, volumes, profiles and loopback ports. Local compose.yml remains independent.

## Build and recovery

The backend uses a temporary PostgreSQL 17 container. Jenkins publishes JUnit results and archives JaCoCo and Vitest coverage. High and critical Trivy findings block publishing. Builds time out after 60 minutes. Jenkins keeps 20 build records and artifacts for five builds.

After Compose reports readiness, the deployment checks both portal titles and the backend health endpoint. On startup or smoke failure it tries to restore the previous matching pair of running application images and checks them again. The job still fails. Keep previous images available. A first deployment, interrupted agent or same-revision retry may require manual recovery. Rollback does not revert database migrations or Compose configuration. Use backward-compatible migrations and maintain database backups.
