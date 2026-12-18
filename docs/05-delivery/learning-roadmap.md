# Learning roadmap

Use a short engineering note for each significant feature. Start from a business scenario, trace the implementation and explain the evidence in your own words.

| Phases | Practice | Interview question to answer with evidence |
|---|---|---|
| 0–1 | Maven aggregation, Java boundaries, Angular libraries, typed forms, Signals and RxJS | How do the build and import rules keep features independent? Show a boundary test and a lazy route. |
| 2–3 | Spring Security, OAuth2 BFF, Redis sessions, BPMN and independent decisions | What happens when a session is revoked or two reviewers decide simultaneously? |
| 4 | Kafka, transactional outbox, consumer receipts and SSE | How does a consumer handle a crash after commit but before acknowledgement? |
| 5–6 | BigDecimal, SQL constraints, isolation, JPA mapping and saga recovery | Which invariants belong in PostgreSQL and how does a lost reply avoid a second account? |
| 7–9 | Cash reconciliation, holds, concurrency, Quartz and external calls | Why can a payment be confirmed while settlement remains open? Trace the two postings. |
| 10–11 | DMN, weighted decisions and restartable Spring Batch processing | How can an investigator reproduce an earlier decision after a policy change? How does month-end resume? |
| 12–13 | SLA timers, private evidence, aggregate SQL, JasperReports and audit provenance | How do reports remain scoped when the same user changes branches? |
| 14 | Playwright, k6, Micrometer, OpenTelemetry and deployment | Which measured constraint on the 8 GB machine influenced the final architecture? |

## Feature walkthrough template

1. Explain the user need, actor, rule and failure that matters most.
2. Identify the selected technology and one reason it fits the feature.
3. Trace the request from an Angular action through the BFF, Java service and database to the resulting event or screen.
4. Name the actual files, classes, migrations and tests in the change.
5. Walk through the critical lines and the invariant they protect.
6. Compare one alternative using reliability, complexity and resource use.
7. Reproduce a success and a failure. Capture a sanitized test result, trace or query plan.
8. Write one interview question and explain the answer using this feature's evidence.

Keep the walkthrough with the relevant issue or module and link the implementing commit. Use demonstrated behavior and measured results in portfolio claims.
