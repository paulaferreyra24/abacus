# Architecture

## Overview

```
 Angular    HTTP (JSON)                              SQL
 web app ──────────────▶ api ──▶ application ──▶ ports ◀── infrastructure ──▶ PostgreSQL
                                     │                         (JPA adapters)
                                     ▼
                                   domain
                     (Money, LedgerTransaction, rules)
```

One Spring Boot process and one PostgreSQL database. The code is split in four layers
inside one Maven module; ArchUnit tests enforce the dependency rules (CLAUDE.md §2).

| Layer            | Holds                                                         | May depend on              |
| ---------------- | ------------------------------------------------------------- | -------------------------- |
| `domain`         | Value objects and rules. No I/O, no framework, no clock.      | JDK only                   |
| `application`    | Use cases and the ports (interfaces) they need.               | `domain`, Spring `@Transactional` and stereotypes |
| `infrastructure` | Port implementations: JPA entities and repositories, clock.  | `application`, `domain`, Spring, JPA |
| `api`            | Controllers, request/response DTOs, error mapping, security.  | `application`, `domain`, Spring Web |

## The ledger

Every movement of money is a **ledger transaction**: a set of **entries**, each one a
signed amount on one account. A transaction is only valid when its entries add up to zero
(ADR-0003). A transfer of 100.00 from Ana to Bruno is:

| Account | Amount   |
| ------- | -------- |
| Ana     | −100.00  |
| Bruno   | +100.00  |

A top-up takes money from the **external funding** system account, which is allowed to go
negative: its balance is the total money that has entered the system, with the sign flipped.
Because every transaction sums to zero, the sum of all balances is always zero.

Each account also stores its current balance, updated in the same database transaction as
its entries. That makes reading a balance cheap; reconciliation (US-10) checks that the
stored value still equals the sum of the entries.

## Where each guarantee lives

| Guarantee                     | First line                                      | Second line                       |
| ----------------------------- | ----------------------------------------------- | --------------------------------- |
| Transaction sums to zero      | `LedgerTransaction` refuses to be built otherwise | Deferred constraint trigger (also checks currency) |
| Balance never negative        | Domain rule checked under a row lock            | `CHECK (balance >= 0)` for user accounts |
| History never edited          | No update/delete paths in code                  | Trigger rejects UPDATE and DELETE |
| Money moves exactly once      | Idempotency key stored in the same transaction (ADR-0005) | Primary key on (account, key) |
| No lost updates               | `SELECT … FOR UPDATE` in a fixed account order (ADR-0004) | Reconciliation (US-10)   |
| Refunds never exceed the transfer | Refunded total read under the recipient's lock (ADR-0007) | Deferred trigger on refunds |
| Stored balances match the ledger | Balance written with its entries in one transaction | Reconciliation, nightly and on demand (ADR-0008) |

The database rules are deliberately redundant: if a bug ever slips past the domain, the
transaction fails instead of corrupting the books.

## Request flow: send money

1. `api` validates the request shape, parses the amount and reads the `Idempotency-Key` header.
2. `application` opens a database transaction and looks up the key. A match returns the
   stored result; a match with a different request is rejected. Only then is the recipient's
   alias resolved, so a retry replays even if that alias changed meanwhile.
3. It locks both accounts with `SELECT … FOR UPDATE`, always in ascending id order so two
   opposite transfers cannot deadlock.
4. `domain` decides: checks the amount, the currencies and the funds, and builds the
   balanced `LedgerTransaction` with the new balances.
5. Under the lock, the key is looked up again: an identical request may have committed while
   this one waited.
6. `infrastructure` writes the transaction, its entries (with the balance after each one),
   both balances and the idempotency key. At commit, PostgreSQL checks that the entries
   balance.

## Persistence

- **Writes** go through JPA entities in `infrastructure`, mapped by hand to and from the
  domain records. Entities never leave that layer.
- **Reads** for history and lookups are plain SQL with `JdbcClient`: a read model needs rows,
  not entities. Both share the same database transaction, so the ledger writer flushes before
  any JDBC read of the rows it just wrote.
- **Schema** is owned by Flyway (`db/migration`); Hibernate only validates it at startup.
- **History** pages by entry id (keyset pagination): stable while new movements arrive,
  and as fast on page 1,000 as on page 1.

## API

REST under `/api`, documented with OpenAPI at `/swagger-ui.html`. Amounts are strings
with two decimals. Refusals are RFC 9457 problem details with a stable `code`
(`insufficient-funds`, `idempotency-key-reused`, …); the mapping from refusal to HTTP status
is an exhaustive `switch` over sealed types, so a new refusal does not compile until it has one.

## Security

Details and alternatives in [ADR-0006](adr/0006-authentication.md).

- **Tokens.** Sign-up and sign-in return a signed JWT (HS256, one hour) whose subject is the
  user and whose `wallet` claim is their wallet. The API keeps no session; every request is
  checked by Spring Security's resource server, and a missing or invalid token gets a 401
  problem with `WWW-Authenticate: Bearer`.
- **Ownership lives in `application`.** Each use case receives a `Caller` built from the token
  and checks it owns the wallet before doing anything. Another user's wallet answers exactly
  like a wallet that does not exist (404), so ids cannot be probed.
- **Passwords** are Argon2id hashes. Sign-in compares against a dummy hash when the email is
  unknown, so the answer and its timing do not reveal which emails have accounts.
- **Throttling is a domain rule.** `SignInThrottle` decides from the recent failures and `now`
  whether an email is locked; attempts are stored in PostgreSQL in a transaction that does not
  roll back on a wrong password, so the lock survives restarts and works across instances.

## Web app

Details and alternatives in [ADR-0009](adr/0009-web-app.md).

- **Same origin.** The Angular app calls `/api` on its own origin (a dev-server proxy locally),
  so there is no CORS to configure and the token never goes to another host: the interceptor
  only adds it to `/api/` requests.
- **Session.** The token lives in `sessionStorage`, gone when the tab closes. A 401 on a request
  that carried a token ends the session, clears every `abacus.*` key and sends the user to
  sign in with a "session ended" notice.
- **One key per intended movement.** Reviewing a transfer creates a draft with a fresh
  idempotency key, stored in `sessionStorage`. Every send of that draft — a double click, a
  retry after a network error, a retry after a refresh — uses the same key, so the API's
  exactly-once guarantee (ADR-0005) reaches the user. Editing or cancelling forgets the draft;
  only a new intention gets a new key.
- **Amounts stay strings.** The app never turns money into a JavaScript number: input is
  normalised by a regex, display is formatted digit by digit.
- **Errors by code.** Refusals are shown from the problem's `code`, and a network error or 5xx
  says the outcome is unknown and that retrying is safe.

## Corrections and audit

- **Refunds** (ADR-0007) reuse the movement pipeline: the use case loads the original transfer
  through the `Journal` port, then the same idempotency and locking steps as a transfer run,
  and `Ledger.refund` decides. The total already refunded is read after the recipient's row is
  locked; every refund of a transfer debits that recipient, so refunds of one transfer queue up.
- **Statements** (ADR-0008) are a read: the balance before the month plus every entry in it,
  in one REPEATABLE READ snapshot. `Statement` refuses to exist unless every line continues
  from the previous balance; `api` only formats it as CSV and neutralises cells a spreadsheet
  would run as formulas.
- **Reconciliation** (ADR-0008) reads raw facts through the `LedgerAudit` port in one snapshot,
  and `Reconciliation` in the domain decides what counts as a discrepancy. Operators run it at
  `GET /api/operator/reconciliation`; a scheduled job in `infrastructure` runs it nightly and
  logs each discrepancy as an error.
