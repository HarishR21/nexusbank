# Release milestones

These are planned Semantic Versioning targets. Create a release only after reviewing the included [roadmap phases](implementation-roadmap.md), [definition of done](definition-of-done.md) and evidence for that revision.

| Target | Phases | Release demonstration |
|---|---|---|
| v0.1.0 | 0–1 | Five independently buildable applications and two navigable portal shells |
| v0.2.0 | 2–3 | Separate authentication realms and independent staff approval |
| v0.3.0 | 4 | Durable event delivery and live notification recovery |
| v0.4.0 | 5–6 | Balanced ledger and approved customer with one first account |
| v0.5.0 | 7 | Funded teller drawer, receipt and reconciled close |
| v0.6.0 | 8 | Authorized internal transfer with replay protection |
| v0.7.0 | 9 | External payment timeout, inquiry and settlement |
| v0.8.0 | 10–11 | Risk investigation and restartable month-end processing |
| v0.9.0 | 12–13 | Customer ticket, financial report and auditor remediation |
| v1.0.0 | 14 | Validated portfolio simulation with repeatable demo and documented limitations |

## Release record

Record the commit, delivered issues, supported contracts, migration steps, deployment environment, verification results, known omissions and links to evidence. Label unfinished controls in intermediate releases. Link outstanding decisions to the [technology inventory](technology-validation-checklist.md). Use patch versions for compatible fixes. Follow the existing production approval path before deploying a release.

For v1 review all 48 acceptance scenarios against their original IDs, document exceptions explicitly and verify the synthetic demonstration on the target host. A version tag does not imply regulatory certification or support for real banking.
