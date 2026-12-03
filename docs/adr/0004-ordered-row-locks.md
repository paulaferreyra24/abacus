# ADR-0004: Serialise money movements with row locks taken in a fixed order

- **Status:** accepted
- **Date:** 2026-12-02

## Context

Two transfers from the same account can arrive at the same moment. If both read the balance
(100.00), both check it against their amount (80.00) and both write, the account ends at
−60.00 or one debit is lost. The check and the write must happen as one step per account.

A transfer touches two accounts. If transfer A→B locks A then B while B→A locks B then A,
each waits for the other: a deadlock.

## Decision

- Every movement runs in one database transaction that first locks all the accounts it
  touches with a single `SELECT … WHERE id IN (…) ORDER BY id FOR UPDATE`.
- Because rows are always locked in ascending id order, two movements over the same
  accounts queue up instead of deadlocking.
- The domain decides with the balances read under the lock, then the new balances, the
  ledger transaction and its entries are written before commit.
- `CHECK (type = 'SYSTEM' OR balance >= 0)` stays as the last line of defence.

## Alternatives considered

| Option                                  | Why not                                                       |
| --------------------------------------- | ------------------------------------------------------------- |
| Optimistic locking (`@Version` + retry) | Under contention on one account most attempts fail and retry; the retry loop is easy to get wrong. |
| `SERIALIZABLE` isolation                | Correct, but every conflict becomes a serialization failure to retry, for the whole transaction. |
| Conditional update (`balance = balance - x WHERE balance >= x`) | Safe for one account, but the decision moves into SQL (against the domain-first rule of CLAUDE.md §2) and does not cover multi-entry transactions. |
| Application-level locks (`synchronized`, Redis) | Breaks as soon as there are two instances, or adds infrastructure. |

## Consequences

- Movements on the same account are serialised; movements on different accounts run in
  parallel.
- Every top-up locks the external-funding account, so top-ups are serialised system-wide.
  Fine at this scale; the fix later is several funding accounts.
- A concurrency test fires hundreds of simultaneous transfers to prove no negative balance,
  no lost update and no deadlock (US-06).
