# Authorization and approval matrix

Use [actor definitions](../01-product/actors-and-responsibilities.md). Evaluate role, branch, ownership, assignment and conflict on the server for every action, including exports and deep links. A requester can ask for a change without gaining execution authority. Arrows specify sequential decisions. A checker cannot approve their own work or act on their personal customer records.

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
| Findings | Auditor | BM or OM responds, auditor closes or reopens |

Comments are optional on approval and mandatory for rejection, correction, override, employee cancellation and manual escalation. Justified OM overrides are limited to explicitly permitted employee and account branch transfers. Preserve the original decision and all independent controls.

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

**Interpretation for review.** The later approval matrix names the BO as fee-waiver maker. This supersedes the original BM proposal. OM approval remains mandatory. The authority for payment-simulator controls still needs an explicit role assignment.
