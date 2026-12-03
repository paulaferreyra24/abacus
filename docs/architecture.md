# Architecture

## Overview

```
            HTTP (JSON)                              SQL
 client ───────────────▶ api ──▶ application ──▶ ports ◀── infrastructure ──▶ PostgreSQL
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
| Transaction sums to zero      | `LedgerTransaction` refuses to be built otherwise | Deferred constraint trigger      |
| Balance never negative        | Domain rule checked under a row lock            | `CHECK (balance >= 0)` for user accounts |
| History never edited          | No update/delete paths in code                  | Trigger rejects UPDATE and DELETE |
| Money moves exactly once      | Idempotency record stored in the same transaction | Unique constraint on the key    |
| No lost updates               | `SELECT … FOR UPDATE` in a fixed account order  | —                                 |

The database rules are deliberately redundant: if a bug ever slips past the domain, the
transaction fails instead of corrupting the books.

## Request flow: send money

1. `api` validates the request shape and reads the `Idempotency-Key` header.
2. `application` opens a database transaction and looks up the key. A finished match returns
   the stored result; a match with a different request is rejected.
3. It locks both accounts with `SELECT … FOR UPDATE`, always in ascending id order so two
   opposite transfers cannot deadlock.
4. `domain` decides: checks the amount, the currencies and the funds, and builds the
   balanced `LedgerTransaction` with the new balances.
5. `infrastructure` writes the transaction, its entries, both balances and the idempotency
   record. Commit.
