# Authorization and approval matrix

Use [actor definitions](../01-product/actors-and-responsibilities.md). Evaluate role, branch, ownership, assignment and maker-checker independence on the server for every action, including exports and deep links. A requester can ask for a change without gaining execution authority. Arrows specify sequential decisions. A checker cannot approve their own work.

| Operation | Maker or trigger | Required authority or condition |
|---|---|---|
| Branch creation, activation, manager appointment | OM | OM within organizational constraints |
| Branch closure | BM | OM after reassignment checks |
| Officer or teller appointment by branch | BM | OM |
| Head-office staff and branch management | OM | OM within fixed roles |
| Additional OM or financial and risk policy change | OM | Different OM |
| Employee transfer | Source BM | Destination BM → OM |
| Onboarding | BO | BM of application branch |
| Additional account | BO after request | Destination BM |
| Closure, dormancy reactivation, nominee add/change/remove | BO | Servicing BM |
| Customer debit freeze | Owning customer | Immediate |
| Administrative freeze or ordinary unfreeze | BO | Servicing BM |
| Temporary protective freeze | Risk Analyst | Immediate with reason. OM for extension or early removal |
| Home or account branch transfer | BO | Source BM → destination BM |
| Name, birth date or KYC correction | BO | Home BM |
| Customer restriction | BO | Home BM |
| Customer block | Risk Analyst or BM | OM |
| Customer unblock | Authorized request with mandatory justification | Independent OM |
| Customer relationship closure | Customer request with eligibility verification | Independent manager after final revalidation |
| Treasury and vault movement | BM | OM |
| Teller opening, top-up or return | Teller | BM |
| Verified cash operation | Teller | Within limits directly, otherwise BM and teller confirmation |
| Cash discrepancy | Teller | BM |
| High-value online payment | Customer | Source account BM |
| Branch-assisted transfer | BO with customer consent | Independent BM even below threshold |
| Reversal | BO or teller | BM |
| Fee waiver | BO | OM |
| Employee MFA recovery | Verified employee | BM for BO and teller, OM for other staff, different OM for OM |
| Risk cases | Risk Analyst | OM assigns or reassigns. Separate financial approval remains necessary |
| Jobs, delivery failures, announcements | OM | Authorized, recorded actions only |
| Payment simulator controls | OM only | Configure simulated outcomes. Machine permissions for submission, status and callbacks are separate. |
| Findings | Auditor | BM or OM responds, auditor closes or reopens |

Comments are optional on approval and mandatory for rejection, correction, override, employee cancellation and manual escalation. Justified OM overrides are limited to explicitly permitted employee and account branch transfers. Preserve the original decision and all independent controls.

## Access scope by role

Permissions are fixed and additive only where expressly granted. The Operations Manager has organization-wide management scope without inheriting teller, KYC verification, investigation, independent audit or other checker duties. No role can approve its own work.

| Actor | Scope and limits |
|---|---|
| Applicant | Own application, corrections and decision history |
| Customer | Own records, accounts and eligible actions subject to active restrictions |
| Banking Officer | Assigned branch and authorized cases. Prepare applications, verify KYC and profile changes, and initiate assisted transfers with consent. |
| Teller | Assigned branch and active drawer. For cross-branch cash operations, locate the specified account and see only verification and eligibility details. No profile editing, unrelated accounts, unrestricted transaction history or document browsing. |
| Branch Manager | Assigned branch, application assignment and explicitly authorized cross-branch stages. Approve only the applicable stage. |
| Risk Analyst | Bank-wide risk cases. Access customer and ledger details relevant to an investigation. |
| Auditor | Masked bank-wide oversight and findings. No operational changes. |
| Operations Manager | Bank-wide management, staffing, policy, escalations, risk oversight and explicitly granted operational controls. |

## Reports and visibility

| Report or workspace | Authorized scope |
|---|---|
| Customer dashboard, statements, tickets and receipts | Owner or expressly authorized staff assistance |
| Onboarding, account lifecycle, employee activity and transfer, SLA and satisfaction | BM for branch, OM bank-wide |
| Transactions, cash, turnaround and reconciliation | BM for branch, OM and masked auditor bank-wide |
| Treasury, trial balance, balance sheet, income, fees, interest and external settlement | OM and masked auditor |
| Fraud investigations | Risk Analyst, OM and authorized masked auditor |
| Dispute reports | Assigned staff, OM and authorized masked auditor |
| Notification failures and batch executions | OM |
| Sensitive documents and audit exports | Explicitly authorized access only, with access recorded |

Auditors may inspect financial entries, decisions and authorized investigations. Their write access is confined to findings and review. They cannot authorize banking requests, change policy, mutate records or post corrections.

The Banking Officer prepares fee-waiver requests for Operations Manager approval. See [authorization enforcement](../04-modules/01-identity-access/README.md#authorization-enforcement) for the checks applied to these permissions.
