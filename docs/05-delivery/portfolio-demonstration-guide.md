# Portfolio demonstration guide

This rehearsal plan describes the target simulation. Select only journeys implemented at the [deployed milestone](release-milestones.md). Label synthetic identities, simulated payments and any unfinished controls clearly.

## Prepare

- Record the revision and active [deployment profiles](../03-architecture/local-deployment.md). Start one environment with the required services. Use the normal application and its ordinary authorization rules.
- Generate a small [synthetic workload](../03-architecture/decisions/0009-migrations-and-initialization.md). Prepare two eligible customers, different maker and checker identities, a funded teller drawer, a risk analyst, an OM and an auditor. Verify the branch manager is present and the settlement asset is funded.
- Open isolated browser contexts for different identities. Use a fresh application and unique payment references for the live journey. Keep a completed period available for the reporting segment.
- Check communication delivery, the simulator's default scenario and the starting balances. Use restricted synthetic mail and hide credentials, OTPs and session identifiers from recordings.

## Rehearse the story

| Step | Action | What to show |
|---|---|---|
| 1 | Submit synthetic KYC, verify as the officer and approve as the manager | The applicant becomes a customer with one account and one welcome notice. |
| 2 | Make a ₹20,000 teller deposit into the new zero-balance account | Check the receipt, drawer movement and ₹20,000 posted balance. |
| 3 | Register an active [fictional beneficiary](../04-modules/10-payment-simulator/README.md) and wait for cooling | Show the masked name, OTP verification and the distinction between saved and eligible destinations. |
| 4 | As OM select timeout. As customer submit ₹10,000 externally and complete applicable verification | Trace ₹10,005 reserved including fee. While unresolved, posted funds remain ₹20,000 and available funds are ₹9,995. Use history if confirmation arrives quickly. |
| 5 | Follow confirmation and settlement | Show ₹9,995 posted, no remaining hold and one fee. Use a separate funded fixture for duplicate callback or settlement failure. |
| 6 | Use the risk preview, then inspect a prepared held instruction | Explain score contributions and show that clearing risk does not replace required managerial approval. |
| 7 | Open a completed statement and follow a recorded approval through audit | Reconcile the running balance, show masked access and demonstrate that the auditor cannot post corrections. |

## Finish

Restore the simulator default, sign out, record the final balances and keep the evidence. Prepare a short recording, selected screenshots, an architecture diagram and test results for the README. Include a known limitation and the measurement or decision that would justify changing it. Stop unneeded services while preserving the environment's data.
