# ADR-0005: Make money movements exactly-once with idempotency keys

- **Status:** accepted
- **Date:** 2026-12-02

## Context

A client sends a transfer, the connection drops, and it does not know whether the money
moved. If it retries, the transfer must not happen twice. If it does not retry, the money
must not silently fail to move. Only the server can tell the two cases apart.

## Decision

- Every request that moves money (top-up, transfer) carries an `Idempotency-Key` header
  chosen by the client (a UUID is recommended), up to 100 characters. Missing → 400.
- Keys are scoped to the account that starts the movement.
- With the account lock held (ADR-0004), the server looks the key up:
  - **Not found:** the movement runs, and the key is stored with a hash of the request and
    the resulting transaction id, **in the same database transaction**. Either both are
    committed or neither.
  - **Found, same request hash:** nothing moves; the original result is returned with the
    header `Idempotent-Replayed: true`.
  - **Found, different request:** 422 `idempotency-key-reused`.
- Only successful movements are stored. A refused request (for example insufficient funds)
  moved nothing, so retrying it simply decides again.
- `PRIMARY KEY (account_id, key)` is the backstop if two requests ever race past the lock.

## Alternatives considered

| Option                                 | Why not                                                         |
| -------------------------------------- | --------------------------------------------------------------- |
| Deduplicate by content (same amount and recipient within N minutes) | Blocks legitimate repeated payments, and the window is arbitrary. |
| Store the key in Redis before running  | Not atomic with the ledger write: a crash in between loses or duplicates. |
| Store refused results too (as Stripe does) | Replays errors faithfully, but a request refused for funds could never succeed later with the same key. |

## Consequences

- Because the lookup happens under the account lock, two simultaneous requests with the
  same key are serialised: the second one sees the first one's committed key and replays.
- Keys are kept forever for now; a retention period (for example 30 days) can come later.
- Clients must generate one key per intended movement and reuse it only for retries.
