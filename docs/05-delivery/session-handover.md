# Session handover

23 December 2026 · E02 · US02-06 payment verification

Current branch feature/us02-06-payment-verification from b024ffa stacks #64 on #60, #56, #52 and #48. Tasks #65 through #67 cover transaction-specific OTP. Read [status](implementation-status.md) and [payment verification](../../backend/keycloak/README.md#payment-verification). The developer manages startup. Preserve unrelated planning files and .gitignore changes.

Read [AGENTS.md](../../AGENTS.md) and [status](implementation-status.md). Branch feature/us02-01-customer-auth starts at caae64c on the stacked E01 branches. Last verified development merge was 8cf5ad6. Check Git again. Preserve the unrelated .gitignore edit. The developer owns pushes, merges, tag removal, Jenkins and Taiga.

## Verified locally

After the Jenkins Gateway startup failure, 73fae85 corrected shared security configuration. The follow-up reactor verification passed with two Gateway and four staff tests selected. See [status](implementation-status.md). The full Jenkins run with PostgreSQL remains pending.

At E02 end the provider compiled, the affected Java reactor modules test-compiled, both Angular application compilers passed and Node parsed the disposable harness. No runtime tests or services were started for this story. Earlier runtime evidence below applies only to US02-01.

Story #44, tasks #45–47 through b17e520. The developer chose backend/keycloak for the independent provider, themes and realms. Keep Compose and test orchestration in infrastructure. Follow the [identity guide](../../backend/keycloak/README.md). The final disposable test passed both identities and cleaned up. First startup can take several minutes. Keycloak email templates require a mutable attributes map. Use the actual JVM from java.home on Windows to avoid orphan processes.

## Remaining work

The developer agreed to include [E02 stabilization in E03](taiga-backlog.md#e03-organization-and-approvals). Start with authenticated local Compose startup and synthetic users alongside US03-01. Track the remaining identity checks through E03 and keep E02 functional acceptance open until verified.

- On 23 December the local Compose full and identity profiles gained Keycloak, Redis and Mailpit. The developer will run setup and startup personally. Verify build, readiness and volume reuse from their results. The Compose identity profile selects containers. The separate Spring identity profile activates Gateway login in the isolated test.

- No push, merge, shared deployment, Jenkins result or Taiga closure confirmed for this story. Ordinary Nginx and Jenkins still run the previews. The identity profile serves /access on the Gateway using built customer assets. No persistent users or interactive setup were installed.
- Verify browser interaction and theme rendering, OTP expiry, resend and exhaustion, Redis failure, session expiry and production HTTPS before rollout. Review session refresh and Keycloak sign-out. Current logout invalidates the BFF session. The internal Keycloak SPI needs retesting on upgrade. No external SMTP or compromised-password screening.
- Sign-in uses synthetic users. Employee provisioning needs trusted operator input. Future workflows must create pending payment instructions and consume authorization in the posting transaction. Preserve Flyway history.
- Verify US02-02 through US02-06 using fresh realm imports. Include reset replay, invalidated sessions, alert delivery, concurrent verification and database rollback. The password list is a small simulation sample.
- Next is E03 US03-01 Bootstrap banking administration. Confirm actual Taiga IDs and branch base. No stacked merge or deployment assumed.
