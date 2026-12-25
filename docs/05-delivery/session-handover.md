# Session handover

25 December 2026. Full Jenkins authentication and development-only provisioning are committed on the feature branch. See [deployment prerequisites](../jenkins.md#first-authenticated-deployment) before rollout. Shared services and private settings were left untouched.

24 December 2026. Current work is on feature/us03-01-bootstrap-administration from fc68392, stacked on E02. Local development is 37de286 through E01. Check Git for newer changes. Preserve the unrelated .gitignore edit. The developer manages branches, pushes, Jenkins, external credentials, deployment and Taiga. Use synthetic local data only.

All seven E03 stories through #93 have local implementations. The backend suite passed after the transfer correction fix in 78060f3. Read [portal verification](portal-verification.md) for authenticated startup, evidence and remaining checks. Shared deployment and Taiga closure are unconfirmed.

## Next work

- Verify the remaining live workflow timer, upgrade and signed-in journeys. Preserve existing environments and credentials. Default Compose now routes login through the gateways.
- [Identity acceptance before E03 closes](taiga-backlog.md#identity-acceptance-before-e03-closes) is mandatory. Keep E02 open until the outstanding criteria have recorded evidence. The latest disposable applicant journey passed. The registered customer run reached payment verification but stopped at recovery replacement enrollment. Validate invitation replay, real session replacement and remaining browser journeys.
- Preserve Core assignment history and the E02 access projection. Revalidate current manager and branch permissions under lock and prove previous sessions cannot act after a transfer. Future account, customer and cash workflows must register branch obligations. Pending appointment requests already do so.
