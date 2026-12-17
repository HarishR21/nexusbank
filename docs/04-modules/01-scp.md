# 01 · Banking simulation

Demonstrate retail banking end to end using synthetic INR funds and distinct customer and staff experiences.

[Business objective BR-SCP](../01-product/business-requirements.md) · [Rule RULE-SCP and parameters](../02-requirements/business-rules.md) · [Access and approvals](../02-requirements/authorization-matrix.md) · [SRS](../02-requirements/software-requirements-specification.md)

> Only individual customers are eligible. All institutions, identities, cash and payment responses are simulated. Use the same rules during demonstrations.

## FR-SCP-01

Serve applicants and customers through the Customer Portal and authorized staff through the Employee Portal.

**AC-SCP-01** — An applicant can view their own application but cannot enter an employee queue or access a deposit account before approval.

## FR-SCP-02

Support on-demand demonstrations with historical fixtures, eligible manual jobs and controlled payment outcomes in the main application.

**AC-SCP-02** — Run an eligible past period twice. The second run creates no duplicate financial entries.
