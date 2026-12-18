# 08 · Fraud and disputes

Detect suspicious activity and resolve customer claims without granting investigators posting authority.

Discussion 27 · [Risk decisions, investigations and dispute data](risk-design.md) · [Interfaces and verification](risk-contracts.md)

[Business objective BR-RSK](../01-product/business-requirements.md) · [Rule RULE-RSK and parameters](../02-requirements/business-rules.md) · [Access and approvals](../02-requirements/authorization-matrix.md) · [SRS](../02-requirements/software-requirements-specification.md)

> Evaluate fixed weighted rules before execution and monitor patterns afterward. Scores can hold or block transactions. Account freezes require a human decision. Preserve evidence and prior outcomes when reopening.

## FR-RSK-01

Provide versioned risk parameters, score explanations for authorized staff and a side-effect-free assessment preview.

**AC-RSK-01** — High amount, new beneficiary and unknown device yield 65 with default weights. Preview produces no alert or posting. A live payment enters review.

## FR-RSK-02

Route alerts to the central analyst queue for pickup, assignment, evidence collection, false-positive clearance, escalation or confirmed fraud decisions.

**AC-RSK-02** — Clearing a held payment resumes outstanding checks. A blocked payment requires a fresh request. A post-settlement alert creates a case without rewriting a posting.

## FR-RSK-03

Allow analysts to apply a justified temporary debit freeze for up to 24 hours. Require OM approval to extend or remove early.

**AC-RSK-03** — Expiry removes only that freeze. An independent customer freeze still applies.

## FR-RSK-04

Allow one active dispute per completed transaction within 90 days, filed by customer or staff. Support evidence, internal notes, customer replies and reopening on new evidence.

**AC-RSK-04** — Route unauthorized activity to risk, cash discrepancies to BM and general errors to officers. A valid case requires approved reversal, refund or settlement correction. No provisional credit. Explain rejection without disclosing risk rules.
