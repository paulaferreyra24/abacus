# ADR-0003: Record every movement in an append-only double-entry ledger

- **Status:** accepted
- **Date:** 2026-12-02

## Context

The simplest wallet keeps one `balance` column and updates it. Then a balance is only a
number: nobody can say how it got there, and a bug that adds money leaves no trace.
Accounting solved this centuries ago: every movement is written twice, as a debit and a
credit, and the books must balance.

## Decision

- Every movement is a **ledger transaction** with two or more **entries**. Each entry is a
  signed amount on one account. The entries of a transaction **sum to zero**, all in one
  currency.
- Money enters and leaves through **system accounts** (for now, `external-funding`), which
  may go negative. User accounts may not.
- Entries are **append-only**: corrections are new transactions (refunds), never edits.
- Each account stores its **current balance**, updated in the same database transaction as
  its entries, so reads do not sum the whole history.
- The database enforces the rules too: a trigger rejects `UPDATE` and `DELETE` on entries,
  a deferred constraint trigger rejects a transaction whose entries do not sum to zero, and
  user balances have `CHECK (balance >= 0)`.

## Alternatives considered

| Option                         | Why not                                                         |
| ------------------------------ | --------------------------------------------------------------- |
| Balance column only            | No history, no audit, no way to detect a wrong balance.        |
| Balance computed on every read | Always right, but reads get slower as history grows; locking a balance row is also how we serialise transfers (ADR-0004). |
| Event sourcing with a framework | The ledger already is an event log; a framework adds concepts without adding guarantees. |

## Consequences

- Reconciliation is possible: sum of entries per account must equal its stored balance,
  and the sum of all entries must be zero.
- Storage grows with every movement; that is the point.
- Any code path that writes a balance without writing entries is a bug; reconciliation
  (US-10) is how we would notice.
