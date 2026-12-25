# Session handover

23 December 2026 · E02 · US02-05 login protection

Current branch feature/us02-05-login-protection from 942c996 stacks #60 on #56, #52 and #48. Tasks #61 through #63 add throttling, recovery, alerts and sanitized audit. Read [status](implementation-status.md) and [login protection](../../backend/keycloak/README.md#login-protection-and-recovery). Employee provisioning still uses trusted operator input. Developer deferred builds and tests until E02 is complete and manages startup. Evidence below applies only to US02-01. Preserve unrelated planning files and .gitignore changes.

Read [AGENTS.md](../../AGENTS.md) and [status](implementation-status.md). Branch feature/us02-01-customer-auth starts at caae64c on the stacked E01 branches. Last verified development merge was 8cf5ad6. Check Git again. Preserve the unrelated .gitignore edit. The developer owns pushes, merges, tag removal, Jenkins and Taiga.

## Verified locally

Story #44, tasks #45–47 through b17e520. The developer chose backend/keycloak for the independent provider, themes and realms. Keep Compose and test orchestration in infrastructure. Follow the [identity guide](../../backend/keycloak/README.md). The final disposable test passed both identities and cleaned up. First startup can take several minutes. Keycloak email templates require a mutable attributes map. Use the actual JVM from java.home on Windows to avoid orphan processes.

## Remaining work

- On 23 December the local Compose full and identity profiles gained Keycloak, Redis and Mailpit. The developer will run setup and startup personally. Verify build, readiness and volume reuse from their results. The Compose identity profile selects containers. The separate Spring identity profile activates Gateway login in the isolated test.

- No push, merge, shared deployment, Jenkins result or Taiga closure confirmed for this story. Ordinary Nginx and Jenkins still run the previews. The identity profile serves /access on the Gateway using built customer assets. No persistent users or interactive setup were installed.
- Verify browser interaction and theme rendering, OTP expiry, resend and exhaustion, Redis failure, session expiry and production HTTPS before rollout. Review session refresh and Keycloak sign-out. Current logout invalidates the BFF session. The internal Keycloak SPI needs retesting on upgrade. No external SMTP or compromised-password screening.
- Sign-in uses existing verified synthetic users. Registration, activation, onboarding records, live accounts and employee identity remain pending. Preserve V002 and extend minimal owner tables with new migrations.
- Next is US02-06 transaction-specific OTP for payment instructions. Confirm actual Taiga IDs and branch base. Do not assume the stacked branches have merged. Verify US02-02 through US02-05 at epic completion, including fresh realm imports, reset replay, invalidated sessions and alert delivery. The password list is a small simulation sample.
