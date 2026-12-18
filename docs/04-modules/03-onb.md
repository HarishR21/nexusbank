# 03 · Onboarding and KYC

Admit each verified individual once through either online or assisted onboarding.

[Business objective BR-ONB](../01-product/business-requirements.md) · [Rule RULE-ONB and parameters](../02-requirements/business-rules.md) · [Access and approvals](../02-requirements/authorization-matrix.md) · [SRS](../02-requirements/software-requirements-specification.md)

> Email, mobile and simulated PAN must each be unique across customers. Require simulated PAN, Aadhaar and photograph. Signature and additional address proof are optional. Keep rejection reasons and revision history.

## FR-ONB-01

Support [verified email registration and draft resumption](11-iam.md#online-registration), application tracking, branch and product selection, evidence upload and submission. Allow officers to enter assisted applications.

**AC-ONB-01** — A branch applicant can proceed without a digital login. A rejected applicant can reapply with the earlier rejection still visible in history.

## FR-ONB-02

Provide a shared branch queue, officer pickup, BM reassignment, manual KYC checks, correction requests with remarks and resubmission.

**AC-ONB-02** — After correction the officer sees both revisions and the reason. A duplicate PAN blocks creation even on concurrent submissions.

## FR-ONB-03

Require BM approval before generating the customer ID and requesting the first account. The [onboarding saga](../03-architecture/decisions/0002-service-communication.md#onboarding-saga) keeps the application pending until Core Banking confirms account creation. Then upgrade the applicant identity or offer optional activation for assisted customers.

**AC-ONB-03** — Replaying approval yields one customer and one account. Activation by verified customer ID and registered email or staff invitation links to the same customer.
