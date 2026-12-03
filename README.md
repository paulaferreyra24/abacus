# Abacus

A digital wallet built on a double-entry ledger. Users top up money, send it to other
people by alias and see every movement — and the system guarantees that money is never
created or lost along the way.

> **Status:** M1 done — the domain core: money, balanced ledger transactions, top-up and transfer rules. Next: the running ledger on PostgreSQL (M2). See the [roadmap](docs/roadmap.md).

## What it guarantees

- **Books always balance.** Every movement is a ledger transaction whose entries sum to
  zero, so the sum of all balances is zero at every moment ([ADR-0003](docs/adr/0003-double-entry-ledger.md)).
- **No lost cents.** Money is an exact integer number of cents with its currency; floating
  point is banned by an architecture test ([ADR-0002](docs/adr/0002-money-in-minor-units.md)).
- **Tested by trying to break it.** A randomized test runs thousands of top-ups and transfers,
  many of them invalid, and checks after every step that the books balance, no wallet is
  negative, refusals change nothing and every balance can be rebuilt from the ledger.
- **Exactly once.** A retried transfer with the same idempotency key moves money once. _(M2)_
- **Never negative.** Concurrent transfers cannot overdraw an account. _(M2)_
- **History is never edited.** Entries are append-only; corrections are refunds. _(M2, M4)_

## Architecture

Hexagonal: a plain-Java `domain` with the rules, `application` use cases behind ports, and
adapters for persistence (JPA) and the REST API. The dependency rules are **ArchUnit tests**
that run on every build — a wrong dependency, a framework import in the domain, reading the
clock or a `double` field fails it. Details in [docs/architecture.md](docs/architecture.md).

## Run it

Needs JDK 25 and Docker. Maven comes with the project (`mvnw`).

```bash
cd backend
./mvnw verify                 # format, compile, architecture rules, unit and integration tests
./mvnw spring-boot:test-run   # run the API against a throwaway PostgreSQL container
```

To run against a persistent database instead:

```bash
docker compose up -d db       # PostgreSQL on :5434
cd backend && ./mvnw spring-boot:run
```

## Docs

- [Vision](docs/vision.md) — problem, goals, scope and non-goals
- [User stories](docs/user-stories.md) — acceptance criteria for every feature
- [Architecture](docs/architecture.md) — layers, the ledger, where each guarantee lives
- [Decisions](docs/adr/) — ADRs for every hard-to-reverse choice
- [Repository rules](CLAUDE.md) — how work is done here
