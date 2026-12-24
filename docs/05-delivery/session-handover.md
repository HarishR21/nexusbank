# Session handover

24 December 2026. Current work is on feature/us03-01-bootstrap-administration from fc68392, stacked on E02. Local development is 37de286 through E01. Check Git for newer changes. Preserve the unrelated .gitignore edit. The developer manages branches, pushes, Jenkins, external credentials, deployment and Taiga. Use synthetic local data only.

US03-01 #69, US03-02 #73 US03-03 #77 and US03-04 #81 are implemented locally. Read [implementation status](implementation-status.md) for the revisions, results and limitations. See [local setup](../docker-setup.md#authenticated-local-portals) and [staff contracts](../04-modules/02-organization-employees/contracts.md#us03-03-staff-appointments). Authenticated local setup and invitation delivery succeeded before #81. Staff authenticator setup was confirmed. The running stack predates transfers. No shared deployment, merge or Taiga closure confirmed.

## Next work

- US03-05 Review approval requests. Include US03-04 in the next verification batch. Confirm actual Taiga references. Continue implementation first, with batched testing per developer preference. Keep updates visible during long integration runs.
- [Identity acceptance before E03 closes](taiga-backlog.md#identity-acceptance-before-e03-closes) is mandatory. Keep E02 open until the outstanding criteria have recorded evidence. The latest disposable applicant journey passed. The registered customer journey failed after the applicant run. Capture safe stage identifiers on retry without logging credentials, tokens, OTPs or response bodies. Validate invitation replay, real session replacement and remaining browser journeys.
- Preserve Core assignment history and the E02 access projection. Revalidate current manager and branch permissions under lock and prove previous sessions cannot act after a transfer. Future account, customer and cash workflows must register branch obligations. Pending appointment requests already do so.
