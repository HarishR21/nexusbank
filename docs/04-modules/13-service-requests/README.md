# Customer service requests

[Module index](../README.md) | Customer Service | [Design](design.md) | [Contracts and tests](../shared-contracts/service-notification.md)

Route requests to accountable staff while protecting sensitive profile changes.

[Business objective BR-SRV](../../01-product/business-requirements.md) · [Rule RULE-SRV and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> Route customer issues to home branch, account issues to servicing branch and suspected fraud to central risk. Home branch and account branches are independent. One optional nominee per account.

## FR-SRV-01

Allow direct photograph, preference, occupation and income updates. Verify existing identity and new email by OTP for email change. Verify mobile changes using simulated mobile verification. Require evidence and officer review for address changes.

**AC-SRV-01** — Name, birth date and KYC corrections cannot take effect without evidence and BM approval. Contact changes retain the correct identity link.

## FR-SRV-02

Accept profile, account, digital access, dispute, waiver, complaint, enquiry and feedback tickets. Link the relevant business workflow, assignments, timeline, messages, evidence and private notes.

**AC-SRV-02** — A customer cannot see private notes. Cancelling before irreversible execution terminates the pending workflow. Completed postings remain intact.

## FR-SRV-03

Track priority, paused deadlines, reminders, escalation, resolution, acceptance and reopening. Accept optional one-to-five star ratings and comments.

**AC-SRV-03** — Waiting for customer information pauses the clock. After the seven-day reopening window a new ticket must reference the original. Managers see aggregate ratings.

## FR-SRV-04

Support verified activation, deactivation and reactivation independently of account status.

**AC-SRV-04** — Deactivation revokes sessions and leaves branch services available. Reactivation reconnects the existing customer.
