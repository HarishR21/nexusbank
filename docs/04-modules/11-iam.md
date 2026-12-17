# 11 · Identity and access

Separate customer and employee access while enforcing role, branch, ownership and conflict checks.

[Business objective BR-IAM](../01-product/business-requirements.md) · [Rule RULE-IAM and parameters](../02-requirements/business-rules.md) · [Access and approvals](../02-requirements/authorization-matrix.md) · [SRS](../02-requirements/software-requirements-specification.md)

> Use separate customer and employee realms. Employee customers require separate identities and cannot process their own records. Authorization is enforced server-side. A login lock never freezes funds.

## FR-IAM-01

Support applicant and customer email login with password and email OTP by default. Offer verified TOTP enrollment and preference changes, recovery codes and branch-assisted recovery.

**AC-IAM-01** — A customer who chose TOTP cannot silently fall back to email. Enrollment and removal generate audit events and notifications.

## FR-IAM-02

Issue time-limited employee invitations, set passwords at activation and require TOTP for employee ID or email login. Require authorized recovery and fresh enrollment.

**AC-IAM-02** — A used invitation fails on replay. A second successful employee login ends the old session and notifies the employee.

## FR-IAM-03

Provide session listing and revocation, temporary lockouts, rate limiting, suspicious login alerts and single-use expiring password recovery.

**AC-IAM-03** — Suspension, termination, transfer, role changes and MFA recovery invalidate affected access. An old session cannot approve at the former branch.

## FR-IAM-04

Bind transaction OTP to operation, amount and beneficiary. Enforce expiry, attempt limits and single use independently from login.

**AC-IAM-04** — Changing the payee invalidates a code. An employee with a separate customer identity cannot approve their own request.
