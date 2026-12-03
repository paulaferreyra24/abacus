# ADR-0007: Correct transfers with linked refund transactions

- **Status:** accepted
- **Date:** 2026-12-03

## Context

People send money to the wrong alias, or pay twice for the same pizza. The ledger is
append-only (R6), so a mistake cannot be erased: it has to be undone by a new movement that
anyone reading the history can trace back to the original. Partial refunds are common
("you overpaid me 500"), and a refund must never return more than was received, not even
when two refund requests for the same transfer arrive at the same moment.

## Decision

- A refund is a new ledger transaction of kind `REFUND` that moves money **from the
  recipient of a transfer back to its sender**. `ledger_transactions.refund_of` points at
  the original transfer; it is set for refunds and only for refunds.
- **Only the recipient** of a `TRANSFER` can refund it, fully or partly, any number of times,
  as long as the total refunded never exceeds the original amount. Top-ups and refunds cannot
  be refunded.
- Refunds are possible for **30 days** after the transfer (`Limits.REFUND_WINDOW`). Later,
  the recipient can still send the money back as an ordinary transfer.
- The domain decides every rule (`Ledger.refund`). It is given the original transaction and
  the amount refunded so far, read **while holding the recipient's row lock**. Every refund
  of a transfer debits that same recipient, so concurrent refunds of one transfer are
  serialized by the lock that already protects the balance (ADR-0004): the second one sees
  the first one's amount.
- Refunds move money, so they need an `Idempotency-Key`, scoped to the recipient's wallet
  like any other movement (ADR-0005).
- A transaction the caller's wallet is not part of answers 404, like a wallet that is not
  theirs (ADR-0006). One they are part of but cannot refund answers 422 `not-refundable`.
- Second line of defence: a deferred constraint trigger checks at commit that a refund points
  at a transfer, reverses its direction, and that the refunds of that transfer do not add up
  to more than it.

## Alternatives considered

| Option | Why not |
| ------ | ------- |
| Reverse the original entries (delete or negate them) | Breaks R6: history would no longer read as it happened, and the statement for a closed month would change. |
| Store `refunded_amount` on the original transfer | Needs an UPDATE on an append-only table, and is a second copy of a number the ledger already knows. |
| A `refunds` table separate from the ledger | A refund moves money, so it must be a balanced ledger transaction anyway; the link is one column. |
| Let either party start a refund | The sender could take money back without the recipient's agreement; that is a dispute, not a refund. |

## Consequences

- Every refund is visible in both histories with kind `REFUND` and the id of the transfer it
  corrects, and the original transfer is untouched.
- The recipient needs the money to refund it: if they already spent it, the refund fails with
  `insufficient-funds` like any other movement.
- The 30-day window is measured on the server clock against the transfer's `posted_at`.
