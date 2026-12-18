# Onboarding and KYC

[Module index](../README.md) | Customer Service | [Data model](data-model.md) | [Contracts and tests](contracts.md)

Admit each verified individual once through either online or assisted onboarding.

[Business objective BR-ONB](../../01-product/business-requirements.md) · [Rule RULE-ONB and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> Use synthetic information and sample files only. Never enter a real PAN or Aadhaar number or upload real identity documents.

Display this warning before registration and at upload in both portals. Customer Service owns the [application and evidence records](data-model.md). See [interfaces, screens and tests](contracts.md) for the proposed service contracts.

## Eligibility and application form

Accept individual residents of India aged 18 or older. Evaluate age on the submission business date in Asia/Kolkata. Record nationality separately from residence. Allow one active application per applicant across online and assisted channels. Existing customers use the additional-account process.

| Form step | Information |
|---|---|
| Personal | First, middle and last name, date of birth, gender, nationality, marital status, father's or mother's name and photograph |
| Contact | Email, mobile, permanent and communication addresses, with an option to reuse the permanent address |
| Financial | Occupation, annual income range and source of funds |
| Banking | Active retail branch, Savings or Current account, optional nominee and assisted applicant's digital banking preference |
| Evidence | Mandatory simulated PAN, Aadhaar and photograph. Signature and additional address proof are optional. Reuse the photograph uploaded in the personal step. |

Validate synthetic identifier formats, encrypt identifiers and mask displays. Check email, mobile and simulated PAN independently for duplicates at submission and customer creation. Apply the [attachment rules](../../02-requirements/business-rules.md) to every submission.

## Application and verification workflow

```mermaid
flowchart TD
    D[Draft] -->|Valid submission| Q[Branch queue]
    D -->|30 days of inactivity| X[Expired draft]
    Q -->|Officer pickup or BM assignment| V[Under review]
    V -->|Return with reasons| R[Correction required]
    R -->|New revision| Q
    V -->|Evidence verified| A[Pending BM approval]
    A -->|Correction request| R
    A -->|Rejection with reason| J[Rejected]
    A -->|Approved| P[Pending completion]
    P -->|Account confirmed| C[Completed]
    P -->|Unknown outcome| U[Reconcile by application reference]
    U -->|Confirmed| C
    U -->|Unresolved| P
    P -->|Confirmed failure| F[Requires resolution]
    F -->|Issue resolved and approval valid| P
```

- Autosave drafts. Officers enter assisted applications without requiring a customer login. Both channels use the same eligibility, verification and approval checks.
- An officer claims an unassigned case. The application branch manager can assign or reassign it. Record each handover. Review every submitted document version individually and supply a reason for rejection. Block submission to the manager until required evidence and all retained optional files are verified.
- Permit unlimited corrections before final decision. Preserve every submitted revision, its evidence versions and reviewer comments. Replacements require fresh verification. A material edit invalidates previous approvals. Apply the seven-day approval deadline separately from draft inactivity. An expired approval cannot create a customer.
- Only the application branch manager can approve independently of the maker. Keep rejected applications and reasons visible to the applicant. Reapplication creates a new reference. A pending or unresolved execution still occupies the applicant's active slot.

## First account and recovery

Customer Service coordinates the [onboarding saga](../../03-architecture/decisions/0002-service-communication.md#onboarding-saga). After confirmed approval, reserve the unique customer number and create the execution record in one local transaction. Keep the new relationship pending until Core Banking confirms the account. Never hold a database transaction open during the remote call.

Use the application reference for both account creation and status lookup. A timeout leaves the execution pending. Reconcile before retrying. A confirmed failure needs resolution before proceeding. Reuse the existing customer and request key. On confirmation, finalize once, link the online applicant or offer the requested assisted activation and publish the completion event. Notification failure cannot undo onboarding.

## FR-ONB-01

Support [verified email registration and draft resumption](../01-identity-access/README.md#online-registration), application tracking, branch and product selection, evidence upload and submission. Allow officers to enter assisted applications.

**AC-ONB-01** — A branch applicant can proceed without a digital login. A rejected applicant can reapply with the earlier rejection still visible in history.

## FR-ONB-02

Provide a shared branch queue, officer pickup, BM reassignment, manual KYC checks, correction requests with remarks and resubmission.

**AC-ONB-02** — After correction the officer sees both revisions and the reason. A duplicate PAN blocks creation even on concurrent submissions.

## FR-ONB-03

Require BM approval before generating the customer ID and requesting the first account. The [onboarding saga](../../03-architecture/decisions/0002-service-communication.md#onboarding-saga) keeps the application pending until Core Banking confirms account creation. Then upgrade the applicant identity or offer optional activation for assisted customers.

**AC-ONB-03** — Replaying approval yields one customer and one account. Activation by verified customer ID and registered email or staff invitation links to the same customer.
