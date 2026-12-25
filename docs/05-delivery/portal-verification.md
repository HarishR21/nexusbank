# Checking portal login

From infrastructure, use `docker compose up --build -d` after [local setup](../docker-setup.md#authenticated-local-portals). Compose automatically loads compose.override.yml. Specifying only `-f compose.yml` skips authentication. The minimal profile, standalone Angular server and minimal Jenkins deployment do not provide hosted sign-in.

1. Check `docker compose ps` for frontend, api-gateway, employee-gateway, Keycloak and Redis. Wait for gateway readiness.
2. In a private window open [customer](http://127.0.0.1:4200/) and [employee](http://127.0.0.1:4201/). Use the exact loopback address registered in the realms. Expect a redirect to the customers or employees realm before any dashboard. An existing provider session can skip the password prompt.
3. Complete login with a synthetic account and its second factor. The callback returns to /access. Check applicant status or the authorized staff role. Sign out and reopen the root to verify the provider session ended.
4. If a portal shows preview content, check for an old frontend container, a different port or an explicit base-only Compose file. A standalone API gateway on 8085 cannot serve both portal logins.

For isolated testing, build both Angular projects, gateway, Core, Customer Service and the Keycloak provider first. Run `infrastructure/tests/identityTest.ps1` from the repository root. Set `$env:NB_BROWSER='only'` to exercise Chrome or `'both'` for HTTP followed by Chrome. Remove the variable afterwards. Use only generated fixtures. Record results in [implementation status](implementation-status.md).
