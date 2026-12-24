# Session handover

24 December 2026. Current work is on feature/us03-01-bootstrap-administration from fc68392, stacked on E02. Local development is 37de286 through E01. Check Git for newer changes. Preserve the unrelated .gitignore edit. The developer manages branches, pushes, Jenkins, external credentials, deployment and Taiga. Use synthetic local data only.

US03-01 #69, US03-02 #73 US03-03 #77, US03-04 #81, US03-05 #85 and US03-06 #89 are implemented locally. Read [implementation status](implementation-status.md) for the revisions, results and limitations. See [local setup](../docker-setup.md#authenticated-local-portals) and [staff contracts](../04-modules/02-organization-employees/contracts.md#us03-03-staff-appointments). Authenticated local setup and invitation delivery succeeded before #81. Staff authenticator setup was confirmed. The running stack predates transfers. No shared deployment, merge or Taiga closure confirmed.

## Next work

- US03-07 Execute approved work is next. Confirm actual Taiga references. The #81 and #85 verification batch passed through 62c6c2a. Implement US03-07 before running the next batch including #89 through bc35cc1, migrations V017 and V018 and real restart checks for [approval deadlines](../04-modules/08-approvals/README.md#corrections-and-deadlines). Complete outstanding E02 acceptance before closing E03. Keep progress visible.
- [Identity acceptance before E03 closes](taiga-backlog.md#identity-acceptance-before-e03-closes) is mandatory. Keep E02 open until the outstanding criteria have recorded evidence. The latest disposable applicant journey passed. The registered customer journey failed after the applicant run. Capture safe stage identifiers on retry without logging credentials, tokens, OTPs or response bodies. Validate invitation replay, real session replacement and remaining browser journeys.
- Preserve Core assignment history and the E02 access projection. Revalidate current manager and branch permissions under lock and prove previous sessions cannot act after a transfer. Future account, customer and cash workflows must register branch obligations. Pending appointment requests already do so.
