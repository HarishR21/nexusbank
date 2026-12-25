# NexusBank frontend setup

The Angular workspace in `frontend/` contains two applications under `projects/`. Both share one npm lockfile and Angular CLI configuration.

See the [frontend architecture](03-architecture/frontend-architecture.md) for planned libraries, feature structure and client generation. The commands below target the existing applications.

## Run an existing checkout

For the signed-in experience use the [authenticated portals](docker-setup.md#authenticated-local-portals). After a change to the portal bundles or Keycloak theme, rebuild the local images with `.\local.ps1 -Build` from infrastructure. Angular development servers show the separate preview.

The gateway returns the signed-in application at `/access`. Its overview and hash navigation come from [Workspace](../frontend/projects/shared-core/workspace.ts). Each portal selects tools from the permissions returned by `/api/v1/me`. The gateway and owning services still authorize each request. Session monitoring stays active while navigating. Choose Security to review sessions, revoke other sessions and inspect sign-ins. MFA changes take place during hosted authentication.

After building both production bundles, run `node workspace-smoke.mjs` from frontend with Chrome installed. This check intercepts requests with synthetic responses and covers both themes, navigation at 360 and 1280 CSS pixels, staff paging, search and restricted views. It cannot verify live credentials or backend authorization. See [portal verification](05-delivery/portal-verification.md) for that separate check.

For the containerized build of both portals, follow the [Docker setup guide](docker-setup.md). Stop the Compose frontend before starting Angular development servers on the same ports.

Use Node.js 24.15.0 or later in the 24.x series and npm 11.16.0. The workspace includes Angular CLI 22.3.1, so you can run the npm scripts without installing the CLI globally.

From the repository root, install dependencies and start the [customer portal](http://localhost:4200).

```powershell
cd frontend
npm ci
npm start -- customer-portal --port 4200
```

In a second terminal at the repository root, start the [employee portal](http://localhost:4201).

```powershell
cd frontend
npm start -- employee-portal --port 4201
```

The explicit ports let both portals run at once. Run builds and tests from `frontend/`, specifying the application name each time.

```powershell
npm run build -- customer-portal
npm run build -- employee-portal
npm test -- customer-portal --watch=false
npm test -- employee-portal --watch=false
```

To reproduce the [Jenkins](jenkins.md) reports locally, run these commands from `frontend/` after installing dependencies with `npm ci`.

```powershell
npm test -- customer-portal --watch=false --coverage --reporters=junit --output-file=coverage/customer-portal/junit.xml
npm test -- employee-portal --watch=false --coverage --reporters=junit --output-file=coverage/employee-portal/junit.xml
```

Each portal has its own folder under `frontend/coverage/`. Open `index.html` for line and branch coverage. Jenkins reads `junit.xml` for individual test results.

## Check portal navigation

Open /home on port 4200 and /dashboard on port 4201. Reload /accounts and /approvals on their respective portals to check deep links. Each portal loads a preview component on demand. Unknown paths return to its landing page. Staff links illustrate possible workspaces until E02 supplies session permissions. They grant no access to banking data.

At 360, 768 and 1280 CSS pixels check for horizontal overflow. Customer links move from the bottom to a sidebar above 48rem. Employee links wrap above the workspace at 42rem and below. Use Tab and Shift+Tab to inspect focus, Enter to follow links and Space to toggle the employee menu. Check the skip link and confirm focus moves into main after navigation.

## Shared controls and appearance

Use the workspace paths in tsconfig.json. The @nb/utils library parses preferences, @nb/core applies system or explicit appearance and @nb/ui provides the picker and PrimeNG configuration. The separate @nb/ui/directory entry point lets Angular defer the PrimeNG table until Home or Dashboard opens. Add Aura component tokens alongside new PrimeNG controls. Tailwind scans shared-ui for utility classes. Keep the PostCSS configuration in the Docker build context.

On both landing pages, search for Park to see two synthetic branches. Try a blank search for validation, an unknown name for the empty state and Reset for all three rows. Switch between light, dark and system. Reload to check the saved selection and change the OS appearance while in system mode. Only the display preference is stored per origin.

## Customer sign-in

The isolated [identity profile](../backend/keycloak/README.md) serves the customer build at /access and supplies same-origin authentication and session routes. Its entry point loads the access view separately from the preview router. The ordinary Angular development server has no identity proxy.

## Pay preview

Open /pay in the Customer Portal. Search for Cedar, choose Cedar Books and enter 125.50. Review and edit the draft. Cancel or finish the preview to clear it. Leaving Pay or reloading also discards the draft. Opening /pay/review without a draft offers a fresh start.

The [Pay parent](../frontend/projects/customer-portal/src/app/pay/pay.ts) owns one [NgRx Signal Store](../frontend/projects/customer-portal/src/app/pay/draft.ts) across both steps. Each keystroke cancels any outstanding lookup. After 250 ms with at least two characters, the portal fetches a local JSON fixture and filters names in memory. Retry repeats only the lookup. No transfer request is sent.

End preview session exercises the shared session-end event and returns to Home. Authenticated logout and revocation will be connected during identity work. The [Pay tests](../frontend/projects/customer-portal/src/app/pay/pay.spec.ts) simulate a failed search and session termination during a pending request.

## Sample portal client

Both portals register the generated client under /api/v1. Only the HTTP tests exercise the sample operations. There are no live transfer endpoints or changes to preview screens.

After npm ci, run the following from frontend with Java 25 to refresh the checked-in TypeScript from sample-api.yaml. The script downloads OpenAPI Generator 7.17.0 into node_modules if absent, checks SHA-256, generates into a cache and formats the copied sources. Review deleted or renamed operations for obsolete files.

~~~powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File ./generate-api.ps1
git diff -- projects/generated
~~~

Run both test and build commands above. The shared [contract tests](../frontend/projects/shared-core/http.contract.ts) use synthetic data and Angular HTTP testing providers. Keep generated files separate from handwritten logic. Pass opaque cursors through unchanged and stop on null. Keep amounts as decimal strings.

For this sample, the BFF will need to issue a readable XSRF-TOKEN cookie for the X-XSRF-TOKEN header. Session cookies remain HTTP-only. The [interceptor](../frontend/projects/shared-core/http.ts) rejects missing CSRF tokens and invalid transfer keys locally. A [confirmed transfer](../frontend/projects/shared-core/confirmed-transfer.ts) retains its key across explicit attempts. Reconcile uncertain outcomes before calling retryAfterReconciliation. The caller must perform this check. A changed instruction requires fresh confirmation. Server authorization and durable duplicate prevention remain future work.

## Original Angular CLI setup

These commands document how the workspace was created. Skip them for an existing checkout. To recreate it, start in a directory without a `frontend/` folder and make the `ng` command available with `npm install --global @angular/cli@22.3.1`.

```powershell
ng new nexusbank-frontend --directory=frontend --no-create-application --skip-git --package-manager=npm
cd frontend
ng generate application customer-portal --routing --style=scss --standalone --ssr=false
ng generate application employee-portal --routing --style=scss --standalone --ssr=false
```

The first command creates an empty workspace named `nexusbank-frontend` in `frontend/`, selects npm and skips creating a nested Git repository. The next two Angular commands generate standalone applications with routing and SCSS. Both use client-side rendering with server-side rendering disabled.
