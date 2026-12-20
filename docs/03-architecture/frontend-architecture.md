# Angular frontend architecture

Discussion 32 · Accepted design for the [Customer and Employee Portals](portal-design.md). Use the [setup guide](../frontend-setup.md) for the current checkout and the [verification plan](frontend-verification.md) for implementation checks.

## Workspace and dependencies

Retain one Angular CLI workspace, two independently built applications, one npm lockfile and shared TypeScript configuration. The [workspace](../../frontend/angular.json) defines customer-portal and employee-portal. The [package manifest](../../frontend/package.json) includes Angular 22, TypeScript 6, RxJS, Vitest and Prettier. The three source libraries expose TypeScript entry points through tsconfig.json. Appearance preferences and a sample directory are implemented. The [Pay preview](../frontend-setup.md#pay-preview) shares one component-scoped NgRx Signal Store across child routes. A generated sample client and portal HTTP interceptor are configured. Authenticated sessions and banking workflows remain planned.

| Project under frontend/projects | Ownership |
|---|---|
| customer-portal | Mobile-first customer journeys and onboarding |
| employee-portal | Role-specific staff navigation, operational workflows and oversight |
| shared-ui | PrimeNG-based components, shared layouts, accessible controls, styles and theme tokens |
| shared-core | Session interfaces, HTTP interceptors, error mapping and authenticated SSE transport |
| shared-utils | Pure formatters, validators, common types and data transformations |

Each application composes libraries through their public exports. Keep shared-utils independent of portal state and HTTP. Keep shared-ui presentational and pass data and actions through component inputs and outputs. Shared libraries cannot import applications. Keep portal-specific policy, navigation, API adapters and workflows inside the owning application. Share a component only when its meaning and behavior agree across consumers.

## Feature layout

Use standalone, zoneless-compatible components with OnPush change detection. Organize the two applications by feature. This transfer example illustrates the proposed layout. Create folders as the feature needs them.

```text
src/app/
  app.ts
  app.config.ts
  app.routes.ts
  core/
    auth/
    guards/
    interceptors/
    configuration/
    services/
  layout/
    header/
    sidebar/
    navigation/
    footer/
  shared/
    components/
    directives/
    pipes/
  features/
    transfers/
      transfers.routes.ts
      pages/
        transfer-list/
        transfer-create/
        transfer-details/
      components/
        beneficiary-selector/
        transfer-summary/
      services/transfer-api.service.ts
      state/transfer.store.ts
      models/
        transfer.model.ts
        transfer-request.model.ts
      validators/
```

The application root configures providers, session bootstrap and lazy routes. Portal core configures shared infrastructure for its own BFF. The layout owns navigation. Portal shared code serves several features within one application. Pages coordinate user journeys. Keep request mapping and orchestration out of reusable controls.

## State and lifetime

| State | Owner and lifecycle |
|---|---|
| Dialogs, visibility and simple results | Native Angular Signals and computed values scoped to a component |
| Inputs, validation and pending changes | Typed Reactive Forms with local validators and mapped server errors |
| Session, permitted actions, preferences and notification counts | Application-scoped NgRx Signal Stores initialized per signed-in identity |
| Transfer and onboarding wizards, approval queue | Feature-scoped NgRx Signal Stores shared by child routes and cleared on completion, cancellation or identity change |
| Searches, streams and asynchronous operations | RxJS with subscription cleanup. Debounce searches and cancel superseded reads. |

Keep authoritative balances, entitlements, approval states and transaction outcomes on the server. Restore permitted drafts from the owning service. Persist only harmless display preferences such as theme locally. Clear account data, drafts, query caches, pending subscriptions and identity-specific stores on logout. Ignore responses from an earlier session.

## API integration

```mermaid
flowchart LR
    P[Page] --> S[Feature store or service]
    S --> A[Feature API adapter]
    A --> C[Generated Angular client]
    C --> H[HttpClient and interceptors]
    H --> B[Portal BFF]
    B --> M[Owning service]
```

Generate TypeScript Angular clients from the portal-facing OpenAPI contracts using OpenAPI Generator. Validate the generator against Angular 22 and TypeScript 6 before introducing it. Pin the verified version and keep generated sources separate from handwritten adapters. Regenerate from the specification and compile both portals after contract changes. Exclude private service endpoints. Keep the [REST standard](rest-api-standard.md) for decimal strings, cursors and RFC 9457 errors.

Use functional interceptors for correlation IDs, CSRF on trusted cookie-authenticated mutations, Problem Details mapping, session expiry, selective progress indicators and idempotency header propagation. Exclude long-lived streams from page loading indicators. Show safe error text and a correlation reference. Preserve a valid session on 403 and explain the denied action.

For a transfer, create the idempotency key once when the user confirms the exact instruction. Disable repeat submission while pending. An uncertain result must lead to status lookup or reconciliation. Never automatically retry a financial command. Preserve the key for an explicit retry of the same instruction. Changed details require fresh review, authorization and a new key.

## Session and navigation

Use [hosted Keycloak flows and BFF sessions](../04-modules/01-identity-access/contracts.md) in the correct portal realm. The BFF manages tokens and the secure HTTP-only session cookie. Never place access or refresh tokens in Angular storage. After authentication, load `GET /api/v1/me` and resolve the permitted next screen.

Functional guards, navigation filters and permission directives use current permitted actions. The backend rechecks every operation and resource. Warn before session expiry using server timing. On logout call `POST /auth/logout`, close streams, clear state and signal other tabs of the same portal to reset. Handle revocation and expired sessions centrally without replaying commands after sign-in.

## Live updates

Open one authenticated [SSE stream](../04-modules/shared-contracts/service-notification.md) per active signed-in portal tab. Share it through shared-core. Route change hints to the notification store, approval queue, dashboard and active ticket view. Refresh only affected authorized REST data. Coalesce repeated hints.

On transient disconnect use bounded reconnect delays. On reconnect fetch missed inbox entries and unread counts, then refresh active queues and records. Stop reconnecting after logout or revoked access. Use the same identity checks for late events as for HTTP responses.
