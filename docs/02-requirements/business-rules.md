# Business rules and operating defaults

The module rules below are shared constraints. Monetary amounts and configurable durations are simulation defaults. Apply approved changes prospectively and retain versions, effective dates and earlier calculations.

| Rule | Constraint |
|---|---|
| RULE-SCP | Only individual customers are eligible. All institutions, identities, cash and payment responses are simulated. Use the same rules during demonstrations. |
| RULE-ORG | Head office holds the treasury and has no customer accounts. Maintain at least two active Operations Managers (OMs), one active Branch Manager (BM) per active branch and one fixed role per employee. Assume BM availability. |
| RULE-ONB | Individuals aged 18 or older who reside in India may apply. Allow one active application per applicant. Email, mobile and simulated PAN must each be unique across customers. Require simulated PAN, Aadhaar and photograph. Signature and additional address proof are optional. Keep rejection reasons and revision history. |
| RULE-ACC | Savings and Current accounts open at zero, with no overdraft or minimum balance. Allow multiple accounts of either type. Available balance equals posted ledger balance minus active holds. Account number survives branch transfers. |
| RULE-LED | Post balanced, immutable double entries in INR. Never edit balances directly. Apply concurrency checks and idempotency to postings. Opening capital defaults to ₹100 crore once. Route interbranch cash through treasury. |
| RULE-TRF | Reserve principal and applicable fee once. Release on confirmed failure or eligible cancellation. An uncertain external response leaves the hold in place until reconciliation. Charge only on success. |
| RULE-APR | No self-approval, bulk decisions or bypass of financial checks. Use fixed sequential workflows. Only the first valid decision per stage and revision succeeds. |
| RULE-RSK | Evaluate fixed weighted rules before execution and monitor patterns afterward. Scores can hold or block transactions. Account freezes require a human decision. Preserve evidence and prior outcomes when reopening. |
| RULE-FIN | Calculate Savings accrual on daily closing ledger balance including holds, multiplied by the applicable annual rate divided by 365 or 366. Use BigDecimal, retain accrual precision and round the credit to paise using HALF_EVEN. Current accounts earn no interest. |
| RULE-SRV | Route customer issues to home branch, account issues to servicing branch and suspected fraud to central risk. Home branch and account branches are independent. One optional nominee per account. |
| RULE-IAM | Use separate customer and employee realms. Assume employees and customers are distinct people. Authorization is enforced server-side. A login lock never freezes funds. |
| RULE-NTF | Use fixed templates, masked identifiers and authenticated links. Exclude passwords, tokens, full document numbers and confidential investigations. Keep OTP values out of logs and history. |
| RULE-RPT | Preserve posted financial records, monthly statements and append-only business audit history indefinitely in the simulation. Mask sensitive fields. Record access to sensitive data and exports, including auditor activity. |

## Accounts and cash

[Customer status](../04-modules/04-customer-management/README.md) (Active, Restricted, Blocked, Closed), login state and each account's status are independent. Apply all active restrictions. Keep authorized history available for every account state. Closing the last account preserves the customer relationship. Relationship closure is a separate approved action.

| Account state | Incoming transfers and deposits | Outgoing transfers and withdrawals |
|---|---|---|
| Active | Yes | Yes |
| Debit frozen | Yes | No |
| Fully frozen | No | No |
| Dormant | Yes | No |
| Closed | No | No |

This table covers customer operations. System corrections, interest and reversals follow their own authorization and posting checks. Teller reconciliation uses total cash only. Never close automatically at midnight.

### Teller cash limits

These configurable INR defaults apply to simulated cash operations. Apply changes through the independent financial policy approval process. See [teller workflows](../04-modules/07-teller-cash/README.md).

| Parameter | Default |
|---|---:|
| Opening drawer allocation | ₹1,00,000 |
| Maximum drawer balance | ₹5,00,000 |
| Deposit requiring BM approval | ₹1,00,000 or more |
| Withdrawal requiring BM approval | ₹50,000 or more |
| Maximum single deposit | ₹5,00,000 |
| Maximum single withdrawal | ₹2,00,000 |

Require both the individual transaction limit and the projected drawer balance to pass. Approval cannot override either maximum.

## Payments

| Category | Per transaction | Daily per customer across accounts |
|---|---:|---:|
| Own accounts | ₹10,00,000 | ₹25,00,000 |
| Registered internal | ₹2,00,000 | ₹5,00,000 |
| Registered external | ₹1,00,000 | ₹3,00,000 |
| One-time | ₹10,000 | ₹25,000 |

- Include pending reservations in limits. Require approval at ₹50,000 or more. Cash limits are configured separately.
- Beneficiary cooling defaults to 30 seconds. Require OTP for one-time and third-party payments. Own accounts require additional verification only when flagged. Scheduled instructions use setup OTP and fresh account and risk checks on execution.
- Internal transfers, statements and account closure are free. External transfers cost ₹5 on success. Display the fee before authorization. Savings earns 3.5% annually. Current maintenance costs ₹100 monthly. Savings maintenance is free.
- Daily, weekly and monthly instructions support end date or occurrence count. Failed occurrences do not move to the next payment.

## Interest and charges

Include the Savings opening date and continue accrual during dormancy and freezes. Defer credit under a full freeze. Use the rate effective on each business date, keep 12 decimal places and round the aggregate credit to paise. Settle outstanding accrual before closure.

Assess Current maintenance for completed calendar months only. Exempt the opening month. Collect whole outstanding fees oldest first without overdrawing or consuming holds. Retry daily, require approval for waivers and refunds, and block closure while charges remain due. Cash deposits and withdrawals are free. See [financial processing](../04-modules/12-finance/design.md).

## Risk defaults

Sum enabled contributions once per triggered rule and cap at 100. Retain the applied rule version. Operations Managers propose changes to weights, thresholds, windows and enablement for independent approval.

| Signal | Initial condition | Points |
|---|---|---:|
| Amount | Above ₹1,00,000 | 30 |
| Velocity | More than five transfers in five minutes | 25 |
| Cumulative | Above ₹2,00,000 in one hour | 25 |
| New beneficiary | Added within 24 hours | 20 |
| Failures | Three failed transactions within ten minutes | 20 |
| Device | Unrecognized | 15 |
| Dormancy | Within 24 hours of account reactivation | 25 |
| Cash | At least three cash movements of ₹50,000 or more each within 24 hours | 30 |
| Pattern | Above three times the mean of at least five comparable successful transactions in the previous 30 days | 20 |

Scores 0–29 proceed, 30–59 require additional verification where applicable, 60–79 hold for review and 80–100 block with critical alert. Unresolved pre-submission risk reviews expire after 24 hours. Never release an uncertain external payment on expiry. See [risk decisions and disputes](../04-modules/11-risk-disputes/design.md).

## Work queues and timing

| Control | Default |
|---|---|
| Approval expiry | Cash 30 minutes, transfers 24 hours, onboarding 7 days, accounts, employees and configuration 3 days |
| Approval reminders | Notify at creation, remind at 50%, escalate to OM at 80%, expire at 100% |
| Service resolution | Critical 4 hours, high 24 hours, medium 3 days, low 5 days. Category sets priority. Record reasons for changes |
| Service escalation | Continuous elapsed time excluding waits for customer information. Remind at 75%, escalate overdue branch tickets to BM and after another 24 active hours to OM. Overdue central risk work goes directly to OM. |
| Service closure | Close on acceptance or seven days after resolution. Allow reopening within seven days of resolution, then require a linked new ticket. Preserve [dispute-specific reopening](../04-modules/13-service-requests/design.md). |
| Audit findings | Critical 24 hours, high 3 days, medium 7 days, low 14 days. Escalate overdue to OM |
| Ordinary message retries | Three additional attempts with delays of 1, 5 and 15 minutes. Separate time-sensitive OTP delivery |
| Attachments | Up to five PDF, JPG, JPEG or PNG files per submission, 5 MB each. Validate content and signature, restrict retrieval and preserve versions |

## Reporting and retention

Use synchronous exports up to 1,000 rows and background processing through 50,000 rows. Reject larger requests without truncation. Retain temporary exports for seven days. Limit custom statements to 12 months per request. Preserve monthly statements, posted financial records and business audit history indefinitely. Validate configurable export limits on the local host. See [reporting rules](../04-modules/15-reporting/design.md).

## Identity defaults

Customer sessions are limited to three and employee sessions to one. Both use 15-minute idle, 8-hour maximum and 5-minute access token lifetimes with remember-me disabled. Require 15 or more password characters, allow long passphrases, block common and compromised passwords and reset after suspected compromise. No periodic rotation. Keycloak owns credentials.

## Processing calendar

Follow the [job schedule and recovery sequence](../04-modules/12-finance/operations.md). Recover missing financial dates in order. Skip missed customer transfer occurrences and notify the customer without collecting arrears. Preserve already dispatched payments for reconciliation.

Use Asia/Kolkata for business dates and UTC for audit timestamps. Transfers run every minute, external reconciliation every five minutes and analytical summaries every 30 minutes. Reconcile teller cash each session. Perform daily vault, balance and ledger checks, dormancy detection, fee retries and previous-day interest accrual after midnight. On the first day of the month complete prior-period accrual before credit, process maintenance charges and generate statements after financial processing. Refresh operational queues via SSE, cash and balances after changes and financial reports on demand or schedule.
