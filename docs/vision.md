# Vision

## Problem

Moving money looks simple: subtract here, add there. In practice the hard part is
everything around it. A request is retried after a timeout and the money moves twice.
Two payments arrive at the same moment and an account ends up below zero. A balance is
edited by hand and nobody can explain, months later, where a cent went.

## Pitch

Abacus is a digital wallet where every movement is recorded twice — once leaving an
account, once entering another — in a ledger that is never edited. Balances are always
explainable from that ledger, retries never charge twice, and concurrent payments never
overdraw an account.

## Goals

1. **Money is conserved.** Every transaction's entries add up to zero. The sum of all
   balances, including the system accounts, is zero at every moment.
2. **Exactly once.** A transfer sent with the same idempotency key moves money once, no
   matter how many times the client retries.
3. **Never negative.** A user account cannot go below zero, even with many simultaneous
   transfers against it.
4. **Auditable.** History is append-only. Mistakes are corrected with new transactions
   (refunds), so the past always reads as it happened.
5. **Simple to run.** One Spring Boot service and one PostgreSQL database.

## Users

- **Account holder:** tops up money, sends it to other people by alias, checks history.
- **Operator:** runs reconciliation and investigates discrepancies.

## Scope — version 1.0

- Sign up and sign in; each user gets an ARS wallet and an alias (`word.word.word`)
- Simulated top-ups from an external funding account
- Transfers between users by alias, with idempotency keys
- Balance, paginated history and a monthly statement (CSV)
- Refunds as compensating transactions
- Reconciliation: books balance and cached balances match the ledger
- REST API documented with OpenAPI; a web app for account holders

## Non-goals (for now)

- Real payment rails (bank transfers, cards, CVU). Top-ups are simulated.
- Several currencies in one transfer, or currency exchange
- Interest, fees, credit or overdrafts
- KYC and anti-fraud beyond basic limits

## Success looks like

- A test fires hundreds of concurrent transfers at one account and the books still
  balance, with no negative balance and no transfer applied twice.
- Any balance can be rebuilt from the ledger alone and matches the stored value.
