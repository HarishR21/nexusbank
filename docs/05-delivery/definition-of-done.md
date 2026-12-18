# Definition of done

Apply these checks to each story. Link evidence in the work item. Mark inapplicable checks with a short reason and identify any blocked verification explicitly.

## Behavior and data

- [ ] Link the business rule, functional requirement and acceptance scenario in [traceability](../02-requirements/requirements-traceability.md).
- [ ] Complete the applicable backend behavior, frontend journey and recovery states. Demonstrate the outcome using synthetic data.
- [ ] Validate inputs, enforce the [authorization matrix](../02-requirements/authorization-matrix.md) on the server and verify a denied request has no unauthorized side effects.
- [ ] Supply versioned migrations for schema changes and verify upgrade and repeat startup.
- [ ] Define transaction boundaries, stable operation references and duplicate handling. Check balances, holds and journal equality for money movements.
- [ ] Record the required success and failure audits, safe errors and correlation references. Keep credentials and sensitive documents out of logs.

## Verification and handoff

- [ ] Pass applicable unit, component, integration and journey tests from the [testing strategy](testing-strategy.md). Record results and unresolved risks.
- [ ] Run relevant format, static analysis, architecture, security and build checks. Review coverage results.
- [ ] Update OpenAPI, AsyncAPI, schemas, examples and generated clients when the contract changes.
- [ ] Update affected module, architecture, configuration and operating guidance. Explain changed decisions and trade-offs.
- [ ] Verify startup, routing and deployment where applicable. Record the revision and environment.
- [ ] Review the diff for unrelated files and secrets, create focused commits and link them to the story.
