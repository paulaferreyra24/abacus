# Abacus

A digital wallet built on a double-entry ledger. Users top up money, send it to other
people by alias and see every movement — and the system guarantees that money is never
created or lost along the way.

> **Status:** M2 done — the ledger runs on PostgreSQL behind a REST API: wallets, top-ups, transfers by alias, idempotency keys and history. Next: accounts and security (M3).
>
> The API has no authentication until M3: do not expose it publicly yet. See the [roadmap](docs/roadmap.md).

## What it guarantees

- **Books always balance.** Every movement is a ledger transaction whose entries sum to
  zero, so the sum of all balances is zero at every moment ([ADR-0003](docs/adr/0003-double-entry-ledger.md)).
- **No lost cents.** Money is an exact integer number of cents with its currency; floating
  point is banned by an architecture test ([ADR-0002](docs/adr/0002-money-in-minor-units.md)).
- **Tested by trying to break it.** A randomized test runs thousands of top-ups and transfers,
  many of them invalid, and checks after every step that the books balance, no wallet is
  negative, refusals change nothing and every balance can be rebuilt from the ledger.
- **Exactly once.** A retried transfer with the same `Idempotency-Key` moves money once and
  returns the original result, even when 20 copies arrive at the same moment
  ([ADR-0005](docs/adr/0005-idempotency-keys.md)).
- **Never negative.** Accounts are locked in a fixed order before each movement, so 200
  simultaneous transfers from a 50.00 wallet produce exactly 50, and opposite transfers never
  deadlock ([ADR-0004](docs/adr/0004-ordered-row-locks.md)). Without the lock, the same test lets
  all 200 through and the books stop matching — that is how we know the test works.
- **History is never edited.** PostgreSQL triggers reject any UPDATE, DELETE or TRUNCATE on
  the ledger, and a deferred trigger rejects any transaction whose entries do not sum to zero.
  Corrections will be refunds (M4).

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

Then open http://localhost:8080/swagger-ui.html, or:

```bash
curl -X POST localhost:8080/api/wallets                       # → id and alias
curl -X POST localhost:8080/api/wallets/<id>/top-ups \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: 1' -d '{"amount":"1000.00"}'
curl -X POST localhost:8080/api/wallets/<id>/transfers \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: 2' \
  -d '{"to":"<other alias>","amount":"250.50","description":"Pizza"}'
curl localhost:8080/api/wallets/<id>/movements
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
