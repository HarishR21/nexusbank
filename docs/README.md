# NexusBank documentation

Start with the [product vision](01-product/product-vision.md) and [scope](01-product/scope-and-exclusions.md). The **functional baseline v1** describes agreed behavior for a portfolio banking simulation. The repository currently contains application scaffolding and deployment infrastructure.

| Reader task | Document |
|---|---|
| Understand the people and terminology | [Actors](01-product/actors-and-responsibilities.md) · [Glossary](01-product/glossary.md) |
| Find business outcomes | [Business requirements](01-product/business-requirements.md) |
| Explore the 13 modules and end-to-end flows | [Software requirements specification](02-requirements/software-requirements-specification.md) |
| Check defaults and exceptions | [Business rules](02-requirements/business-rules.md) |
| Determine who can act or approve | [Authorization matrix](02-requirements/authorization-matrix.md) |
| Locate acceptance scenarios | [Traceability matrix](02-requirements/requirements-traceability.md) |
| Distinguish installed and selected technologies | [Technology baseline](03-architecture/technology-baseline.md) |

## Running the existing project

[Backend](backend-setup.md) · [Frontend](frontend-setup.md) · [Docker](docker-setup.md) · [Jenkins](jenkins.md)

## Decision history and maintenance

The [original discussion](Product%20%26%20Planning/Business-and-func-req.md) preserves alternatives and early proposals. This baseline incorporates the subsequent 13 approvals. Later agreements take precedence, including one operating policy across deployments, two active Operations Managers, optional customer TOTP and a generic external simulator.

Update the module, shared rules, permissions and traceability together when behavior changes. Keep IDs stable. Record architectural trade-offs separately as decisions are validated. Performance and recovery targets, detailed architecture, schema, API contracts, UI navigation and implementation sequencing remain for design discussions.
