# Frontend verification plan

Discussion 32 · Planned checks for the [Angular architecture](frontend-architecture.md) and [portal journeys](portal-design.md). These checks extend [NFR-UI-01 through NFR-UI-10](../02-requirements/non-functional-requirements.md#148-frontend-performance-responsiveness-and-accessibility). Record actual results separately as features are implemented.

## Dependency and build checks

1. Use the [existing workspace](../../frontend/angular.json) and [frontend setup](../frontend-setup.md) as the baseline. Check Angular 22, TypeScript 6 and Vitest compatibility before adopting additional packages.
2. Build a shared PrimeNG form and table in both portals. Verify Tailwind, SCSS, focus indicators, system appearance changes, theme persistence and accessible validation.
3. Generate a representative OpenAPI client for a paged read and an idempotent command. Compile it in both portals. Check decimal strings, Problem Details, typed responses, CSRF handling and preservation of a command key. Confirm generated clients use the configured HttpClient chain.
4. Exercise a route-scoped NgRx Signal Store through navigation, cancellation and session replacement. Verify cleanup, isolation between users and no duplicate requests on repeated component initialization.
5. Lazy-load feature routes, ECharts and bpmn-js. Defer expensive views with Angular `@defer`. Inspect production bundles for unused feature code and retain the limits below for each application.

| Metric | Warning | Error |
|---|---|---|
| Initial production bundle | 500 kB | 1 MB |
| Individual component style | 4 kB | 8 kB |

Measure usable dashboard content within three seconds under NFR-PERF-03. A skeleton alone does not count. Use server-side filtering and pagination. Debounce searches, cancel stale reads and verify out-of-order responses cannot replace newer results. Virtualize long lists when measured rendering cost warrants it.

## Test layers

| Tool | Checks |
|---|---|
| Vitest | Pure formatters, validators, permissions, store transitions and session cleanup |
| Angular Testing Library | Keyboard interaction, form validation, pending state, duplicate submit prevention, empty states and recoverable errors |
| Angular HTTP testing utilities | Interceptors, 401 versus 403, CSRF, correlation, Problem Details, stable keys and no automatic financial retry |
| Playwright | Separate browser contexts for customers, makers, checkers and auditors. Exercise redirects, revocation, multiple tabs and SSE reconnect. |
| axe-core with Playwright | Check representative screens, dialogs and failure states in both themes. Supplement with keyboard and screen reader checks. |
| ESLint and Prettier | TypeScript, templates and consistent formatting under the shared workspace configuration |

Target WCAG 2.2 AA practices. Record browser versions and results for recent Chrome, Edge, Firefox, Safari and mobile Safari. Verify phone, tablet and desktop layouts, chart alternatives, zoom, keyboard focus and non-color status indicators. Use [quality requirements](../02-requirements/non-functional-requirements.md#149-code-quality-maintainability-and-testing) for execution frequency and coverage targets.

## Priority end-to-end journeys

| Journey | Expected evidence |
|---|---|
| Customer onboarding | Applicant corrects a submission and sees one activated account after approval. |
| Login and MFA | Hosted verification returns to the correct portal. Unauthorized routes and direct resource access fail. |
| Beneficiary registration | OTP and cooling apply. Duplicate destinations fail without duplicate records. |
| Internal and external transfers | Review fee and total. Double-click and uncertain response produce one instruction. Check status recovery and final receipt on mobile. |
| Teller deposit and withdrawal | Verify drawer state, balance change, approval threshold and receipt on desktop and tablet. |
| Maker-checker approval | Maker cannot self-approve. Independent decision refreshes the queue and timeline. |
| Fraud investigation | Authorized analyst sees evidence. Customer sees only a safe status. Clearance preserves outstanding approvals. |
| Customer dispute | One active case, protected evidence, customer replies and no exposure of internal notes. |
| Statement generation | Verify running balances, background readiness and denial of cross-customer downloads. |
| Session expiry and recovery | Warning, expiry, stream shutdown and clearing of sensitive state across tabs. Reauthentication never resubmits an uncertain transfer. |

Also interrupt SSE while a ticket or approval changes. Verify one connection per active tab, bounded reconnection, refreshed counts and restored authorized data without repeated notifications.
