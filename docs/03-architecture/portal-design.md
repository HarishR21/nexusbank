# Portal navigation and shared UI

Discussion 32 · Accepted visual direction and screen inventory. Route groups and essential employee phone journeys below are proposed for implementation. Detailed mockups and final color values remain open. Follow the [frontend architecture](frontend-architecture.md) and [authorization matrix](../02-requirements/authorization-matrix.md).

## Customer Portal

Use deep navy and teal, clear typography, rounded summaries and mobile-first layouts. Provide all customer functions on phone, tablet and desktop. Use bottom navigation on phones with Home, Accounts, Pay, Support and More. Expand to a sidebar on desktop. Keep the notification bell and balance visibility control easy to reach.

| Area | Screens and tasks |
|---|---|
| Entry and onboarding | [Hosted login, registration, MFA and recovery](../04-modules/01-identity-access/contracts.md), applicant dashboard, [application, KYC, tracking and corrections](../04-modules/03-onboarding-kyc/contracts.md) |
| Home | [Balances, recent activity, trends, pending items and account filters](../04-modules/15-reporting/design.md) |
| Accounts | Account list, details, opening requests, restrictions and [eligible account actions](../04-modules/shared-contracts/account-ledger.md) |
| Activity and statements | Transaction search and filters, receipt, [monthly statements and custom periods](../04-modules/shared-contracts/reporting-audit.md) |
| Pay | [Own, internal, external and scheduled payments](../04-modules/shared-contracts/payment.md), beneficiary registration, verification, cooling, rename and removal |
| Support | [Create and track requests, reply, upload and rate](../04-modules/shared-contracts/service-notification.md), [raise a dispute and submit evidence](../04-modules/11-risk-disputes/contracts.md) |
| Profile and security | [Personal details, documents and nominees](../04-modules/04-customer-management/contracts.md), password, MFA, session list, login history and protective actions |
| Notifications | Inbox, unread filter, preferences and authorized deep links |

**Transfer journey.** Choose the debit account and destination, enter amount and purpose, then review verified recipient, masked accounts, principal, fee and total. Show required verification and approval steps. Distinguish pending, completed, failed and uncertain outcomes with text. Offer a receipt only for a completed transaction. Conceal balances consistently in cards and accessible labels when visibility is off.

## Employee Portal

Use slate and blue, compact tables, a collapsible sidebar, breadcrumbs, advanced filters and multi-step workflows. Design desktop first with full tablet support. Build one portal with a role-specific dashboard and permitted navigation. Derive actions from the current session and resource state.

| Navigation group | Workspaces |
|---|---|
| Home and organization | [Role dashboard](../04-modules/15-reporting/design.md), [branches, employees and transfers](../04-modules/02-organization-employees/contracts.md) |
| Customer operations | [Onboarding and KYC queues](../04-modules/03-onboarding-kyc/contracts.md), [customer management](../04-modules/04-customer-management/contracts.md), account servicing and digital access |
| Banking | [Teller sessions, cash, vault and approvals](../04-modules/shared-contracts/teller-approval.md), [assisted transfers](../04-modules/shared-contracts/payment.md) and account activity |
| Risk and disputes | [Alerts, held transactions, investigations, protective freezes, disputes and policy preview](../04-modules/11-risk-disputes/contracts.md) |
| Finance | [Interest, charges, reconciliation and job management](../04-modules/12-finance/operations.md) |
| Service and communications | [Ticket queues, SLA, notifications, announcements and failed deliveries](../04-modules/shared-contracts/service-notification.md) |
| Reporting and oversight | [Reports, statements, audit search, findings and remediation](../04-modules/shared-contracts/reporting-audit.md) |
| Administration | Authorized system configuration, [payment simulator controls](../04-modules/shared-contracts/payment.md) and personal security settings |

**Proposed phone scope.** Support login and MFA, session management, notification inbox, dashboard summaries, approval queue inspection, ticket replies and finding status. Prioritize full teller operations, complex approval decisions, configuration and export management on tablet and desktop. Confirm the final phone journeys during screen design.

## Shared component catalogue

Build on PrimeNG, Tailwind CSS layout utilities, SCSS and CSS variables. Use Lucide Angular icons, Apache ECharts and the [read-only bpmn-js viewer](../04-modules/shared-contracts/teller-approval.md#workflow-viewer). Keep heavy widgets in lazy features.

| Group | Components |
|---|---|
| Input | Currency input, OTP entry, account selector, file upload and date-range filter |
| Data | Paginated table, status badge, summary card, masked account, balance display and transaction summary |
| Feedback | Toast, confirmation dialog, inline validation, error panel, loading skeleton and empty state |
| Navigation | Sidebar, mobile navigation, breadcrumbs and notification bell |
| Workflow | Approval timeline, status tracker and workflow viewer |
| Reporting | Chart container with equivalent text or table, filters and export controls |
| Access | Session timeout dialog and permission directive |

## Visual and interaction rules

Persist light, dark or system appearance. In system mode follow operating system changes. Define semantic tokens for surfaces, text, borders, focus and status in both palettes. Share spacing and type scales. Check contrast, keyboard order, visible focus, dialog focus restoration, accessible icon names and announced validation errors. Pair color with text or symbols. Distinguish a loading view, a genuine empty result and an unavailable service. Preserve valid form input through recoverable errors within the active session.

Use the [verification plan](frontend-verification.md) to test these journeys across screen sizes and themes.
