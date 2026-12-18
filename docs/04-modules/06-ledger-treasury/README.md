# Ledger and treasury

[Module index](../README.md) | Core Banking | [Design](design.md) | [Contracts and tests](../shared-contracts/account-ledger.md) | [Teller operations](../07-teller-cash/README.md)

Account for every movement from initial capital through treasury, vaults, tellers and customer accounts.

[Business objective BR-LED](../../01-product/business-requirements.md) · [Rule RULE-LED and parameters](../../02-requirements/business-rules.md) · [Access and approvals](../../02-requirements/authorization-matrix.md) · [SRS](../../02-requirements/software-requirements-specification.md)

> Post balanced, immutable double entries in INR. Never edit balances directly. Apply concurrency checks and idempotency to postings. Opening capital defaults to ₹100 crore once. Route interbranch cash through treasury.

## FR-LED-01

Maintain asset, liability, equity, income, expense and suspense accounts. Record initial funding, approved treasury movements and cash allocations.

**AC-LED-01** — Initialization debits treasury and credits capital once. A ₹10,000 cash deposit debits teller cash and credits the customer deposit liability equally.

## FR-LED-02

Allow one active session per teller and sequential sessions at any time. Require opening allocation and allow top-ups. Verify customers and permit cross-branch cash operations within limits.

**AC-LED-02** — A ₹50,000 withdrawal with ₹30,000 in the drawer leaves both balances unchanged. A high-value withdrawal needs BM approval and teller confirmation.

## FR-LED-03

Capture total cash counted at close. Resolve shortages and surpluses with a reason, investigation and approved adjustment. Return cash to the vault and confirm receipt.

**AC-LED-03** — Expected ₹1,15,000 and counted ₹1,14,500 creates a ₹500 shortage. Closure waits for resolution and confirmed return.

## FR-LED-04

Allow a teller or officer to request a full reversal with reason. Check funds and approval before posting linked compensating entries.

**AC-LED-04** — A second reversal or partial reversal fails. The original posting remains unchanged.
