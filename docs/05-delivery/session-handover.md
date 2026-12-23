# Session handover

23 December 2026 · E02 · US02-04 session controls

Current branch feature/us02-04-session-controls from 8817b8a stacks #56 on employee activation #52 and customer MFA #48. Tasks #57 through #59 add session controls. Read [status](implementation-status.md), [employee setup](../../backend/keycloak/README.md#employee-activation) and [session boundaries](../../backend/keycloak/README.md#portal-sessions). Employee provisioning still uses trusted operator input. Developer deferred builds and tests until E02 is complete and manages startup. Evidence below applies only to US02-01. Preserve unrelated planning files.

Read [AGENTS.md](../../AGENTS.md) and [status](implementation-status.md). Branch feature/us02-01-customer-auth starts at caae64c on the stacked E01 branches. Last verified development merge was 8cf5ad6. Check Git again. Preserve the unrelated .gitignore edit. The developer owns pushes, merges, tag removal, Jenkins and Taiga.

## Verified locally

Story #44, tasks #45–47 through b17e520. The developer chose backend/keycloak for the independent provider, themes and realms. Keep Compose and test orchestration in infrastructure. Follow the [identity guide](../../backend/keycloak/README.md). The final disposable test passed both identities and cleaned up. First startup can take several minutes. Keycloak email templates require a mutable attributes map. Use the actual JVM from java.home on Windows to avoid orphan processes.

## Remaining work

- On 23 December the local Compose full and identity profiles gained Keycloak, Redis and Mailpit. The developer will run setup and startup personally. Verify build, readiness and volume reuse from their results. The Compose identity profile selects containers. The separate Spring identity profile activates Gateway login in the isolated test.

- No push, merge, shared deployment, Jenkins result or Taiga closure confirmed for this story. Ordinary Nginx and Jenkins still run the previews. The identity profile serves /access on the Gateway using built customer assets. No persistent users or interactive setup were installed.
- Verify browser interaction and theme rendering, OTP expiry, resend and exhaustion, Redis failure, session expiry and production HTTPS before rollout. Review session refresh and Keycloak sign-out. Current logout invalidates the BFF session. The internal Keycloak SPI needs retesting on upgrade. No external SMTP or compromised-password screening.
- Sign-in uses existing verified synthetic users. Registration, activation, onboarding records, live accounts and employee identity remain pending. Preserve V002 and extend minimal owner tables with new migrations.
- Next is US02-05 login protection and password recovery. Include failed login events and invalidate both provider and portal sessions on password reset. Confirm actual Taiga IDs and branch base. Do not assume the stacked branches have merged.
