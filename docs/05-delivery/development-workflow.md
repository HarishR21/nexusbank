# Development workflow

Use milestone-based Kanban and small vertical slices. The [roadmap](implementation-roadmap.md) stays in Git. Use Taiga to track active work, estimates and assignments. Refine the current phase and the next dependency as needed.

## Work items

Use the [Taiga backlog](taiga-backlog.md) to create one epic per phase. Add user stories to each epic and track implementation tasks under their story. Keep the reference IDs in titles so commits, reviews and Taiga items can be matched.

| Board state | When to move the item here |
|---|---|
| Backlog | Describe the intended outcome and link the module. |
| Ready | Identify actor, scope, dependencies, acceptance checks and release. |
| In progress | Start a focused branch and record the behavior being changed. |
| Testing | Exercise success, denial and failure cases with synthetic data. |
| Review | Link the diff, migration impact, test evidence and any open concerns. |
| Done | Complete the [definition of done](definition-of-done.md) and merge the reviewed change. |

### Example story

**As a customer, I want a timed-out external transfer to remain traceable so I can check its outcome without paying twice.** See [US09-03](taiga-backlog.md#us09-03-recover-uncertain-payments) for the Taiga entry and [FR-TRF-03](../04-modules/09-transfers/README.md#fr-trf-03) for acceptance criteria.

- [ ] Store the instruction and one reservation. Query by the original processor reference.
- [ ] Show a pending status, preserve it on refresh and offer the receipt after completion.
- [ ] Replay confirmation twice. Verify one debit, one fee and one notification per intended channel.
- [ ] Attach the test result and update the callback contract and troubleshooting steps.

## Branches and commits

Branch from development with a descriptive feature/, fix/, refactor/, test/, docs/ or infra/ name. Merge reviewed changes into development and promote tested revisions through main. Use Conventional Commits such as `feat(ledger): post a balanced journal` or `test(transfers): prevent duplicate settlement`. Keep each commit reviewable and runnable.

The [existing Jenkins arrangement](../jenkins.md) deploys successful non-main branch builds to a single shared development environment. Check the deployed revision before collecting evidence because another branch may replace it. Production deployment from main requires approval. Coordinate migrations with the deployed revision and preserve existing data. No separate demonstration environment is planned.
