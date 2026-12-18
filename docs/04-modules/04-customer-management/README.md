# Customer management

[Module index](../README.md) | Customer Service | [Data model](data-model.md) | [Contracts and tests](contracts.md) | [Profile requirements](../13-service-requests/README.md#fr-srv-01)

Discussion 23 · Customer Service owns the relationship after [onboarding](../03-onboarding-kyc/README.md). The [data model](data-model.md) and [interfaces and tests](contracts.md) describe the proposed implementation. The consolidated employee dashboard is [deferred under FS-17](../../01-product/future-scope.md#customer-management).

## Access by relationship status

Apply the most restrictive combination of customer, digital access and [account rules](../05-accounts/README.md). For example, a restricted customer can receive a transfer only if the destination account also permits credits. Digital deactivation alone leaves branch banking available.

| Customer operation | Active | Restricted | Blocked | Closed |
|---|---|---|---|---|
| View profile and statements | Yes | Yes | Yes | No |
| Raise service requests and disputes | Yes | Yes | Yes | No |
| Receive transfers and cash deposits | Yes | Yes | No | No |
| Initiate transfers or withdraw cash | Yes | No | No | No |
| Open an additional account | Yes | No | No | No |

The matrix covers customer operations. Preserve financial history, pending settlement reconciliation and authorized corrective workflows even when a restriction takes effect.

## Lifecycle

```mermaid
stateDiagram-v2
    [*] --> Active: Onboarding completed
    Active --> Restricted: Officer request and home BM approval
    Restricted --> Active: Restriction lifted
    Active --> Blocked: OM approval
    Restricted --> Blocked: OM approval
    Blocked --> Active: Justified OM clearance
    Active --> Closed: Separate closure approved
    Closed --> [*]
```

A Banking Officer initiates a restriction. A Risk Analyst or Branch Manager can initiate a block. An independent Operations Manager approves blocking and requires a recorded justification for unblocking. Preserve separate account freezes and holds. Recheck the source state and approved version before executing any transition. Use the [authorization matrix](../../02-requirements/authorization-matrix.md) for maker-checker rules.

## Profile and branch changes

Use [FR-SRV-01](../13-service-requests/README.md#fr-srv-01) for direct edits and contact verification. Maintain one registered email and mobile, a permanent address and a communication address that may reuse it. Require evidence and officer review for address changes. Name, birth date and KYC corrections additionally need home BM approval. Keep the customer number immutable and preserve redacted revision and decision history.

For a home branch transfer, an officer prepares the request. The source and destination managers approve in sequence. Apply the new home branch and close the previous history interval atomically. Individual account branches remain unchanged.

## Relationship closure

Closing the final account preserves the customer profile and access to historical statements. For a separate relationship closure request, verify that all accounts are closed and that no financial obligations, transfers, settlements, disputes, investigations or other pending service requests remain. Exclude the closure ticket itself.

Obtain independent managerial approval and recheck eligibility before closure. Leave the relationship open if a dependency cannot confirm eligibility. On success, revoke digital access, close the ticket and preserve financial, profile and audit history. Closed relationships cannot be reactivated in this release.
