# Beneficiaries and transfers

[Module index](../README.md) | Core Banking | [Design](design.md) | [Simulator](../10-payment-simulator/README.md) | [Contracts and tests](../shared-contracts/payment.md)

Move funds once across own, internal and simulated external accounts despite retries and uncertain outcomes.

[Business objective BR-TRF](../../01-product/business-requirements.md) · [Rule RULE-TRF and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> Reserve principal and applicable fee once. Release on confirmed failure or eligible cancellation. An uncertain external response leaves the hold in place until reconciliation. Charge only on success.

## FR-TRF-01

Support registered beneficiaries, one-time payments and own accounts. Verify masked internal names or simulated external details, require OTP to register and apply cooling.

**AC-TRF-01** — Nickname edits retain registration. Changing account or IFSC requires new registration. Removing a beneficiary preserves transaction history.

## FR-TRF-02

Verify ownership, available funds, category limits, authorization and risk. Post internal transfers atomically. Require the source BM for high value and recorded consent plus independent approval for assisted transfers.

**AC-TRF-02** — A cleared high-risk ₹50,000 transfer still waits for approval. Concurrent requests cannot spend the same funds or evade daily limits.

## FR-TRF-03

Use a separate Spring Boot simulator with controlled success, failure, delayed outcome, timeout, duplicate or missing callback and outage scenarios. Query uncertain status with bounded backoff and escalate unresolved cases to an OM.

**AC-TRF-03** — A ₹10,000 external timeout holds ₹10,005. A late success followed by a duplicate posts once. Never blindly resubmit. Manual reconciliation requires evidence.

## FR-TRF-04

Support daily, weekly, monthly and one-off scheduled payments to registered or own accounts. Allow pause, resume, cancellation and authorized manual triggers. Verify setup and material changes by OTP.

**AC-TRF-04** — Only a due occurrence reserves funds. An insufficient balance fails that occurrence and notifies the customer without accumulating arrears. A repeated trigger cannot duplicate execution.

## FR-TRF-05

Allow cancellation before irreversible execution or external submission. Supply completed cash and transfer PDF receipts with reference, time, masked accounts, amount, charges, description and status.

**AC-TRF-05** — After submission cancellation fails. After completion the customer can obtain a receipt and use a dispute or reversal workflow.
