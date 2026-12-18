# Product vision

NexusBank is a fictional multi-branch retail bank. The project gives its developer practical Java, Spring Boot and Angular experience and a portfolio demonstration of how permissions, money movement and failure recovery interact.

## A demonstration that connects the modules

1. An applicant submits synthetic documents. An officer requests a correction and the branch manager approves the revised application.
2. A teller opens a funded drawer and accepts a deposit into the new account. The customer sees the posted balance and receipt.
3. The customer registers an external beneficiary. Once eligible, a transfer times out in the simulator. The customer can see the hold and reduced available balance.
4. A later confirmation settles the payment. Delivering it twice leaves one debit and one fee. The operator can explain the outcome using reconciliation history.
5. An auditor follows the transaction from request through approvals and posting. The customer downloads a statement for the same period.

Success means a reviewer can follow each decision across the two portals, explain who could authorize it, and verify the resulting ledger balances. Historical fixtures and authorized manual jobs make demonstrations repeatable while retaining the same controls.
