# Abacus

A digital wallet built on a double-entry ledger. Users top up money, send it to other
people by alias and see every movement — and the system guarantees that money is never
created or lost along the way.

> **Status:** M4 done — sign-up and sign-in, transfers by alias, refunds, monthly CSV statements and reconciliation, on a double-entry ledger in PostgreSQL behind a REST API. Next: the web app (M5). See the [roadmap](docs/roadmap.md).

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
  Mistakes are corrected with refunds: new transactions linked to the transfer they undo,
  never more than it moved, even when 30 refunds race ([ADR-0007](docs/adr/0007-refunds.md)).
- **The books are checked.** Reconciliation confirms that every currency sums to zero and every
  stored balance matches its entries, on demand for operators and every night; monthly
  statements are built from the ledger and always add up
  ([ADR-0008](docs/adr/0008-statements-and-reconciliation.md)).
- **Only the owner moves the money.** Every money endpoint needs a signed token; another
  user's wallet answers 404, as if it did not exist. Passwords are Argon2id hashes, sign-in
  does not reveal which emails exist, and 5 failures in 15 minutes lock the email
  ([ADR-0006](docs/adr/0006-authentication.md)).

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
curl -X POST localhost:8080/api/auth/sign-up -H 'Content-Type: application/json' \
  -d '{"name":"Ana Gomez","email":"ana@example.com","password":"correct horse battery"}'
# → accessToken, and the wallet's id and alias
TOKEN=<accessToken>; WALLET=<wallet id>
curl -X POST localhost:8080/api/wallets/$WALLET/top-ups -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: 1' -d '{"amount":"1000.00"}'
curl localhost:8080/api/recipients/<other alias> -H "Authorization: Bearer $TOKEN"   # → owner's name
curl -X POST localhost:8080/api/wallets/$WALLET/transfers -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -H 'Idempotency-Key: 2' \
  -d '{"to":"<other alias>","amount":"250.50","description":"Pizza"}'
curl localhost:8080/api/wallets/$WALLET/movements -H "Authorization: Bearer $TOKEN"
curl localhost:8080/api/wallets/$WALLET/statements/2026-12 -H "Authorization: Bearer $TOKEN"   # CSV
```

To run against a persistent database instead:

```bash
docker compose up -d db       # PostgreSQL on :5434
cd backend && ./mvnw spring-boot:run
```

Outside development, set `ABACUS_JWT_SECRET` to a random value of at least 32 bytes; the
built-in default is for local runs only and the app logs a warning while it is in use.
`ABACUS_OPERATORS` lists the emails (comma separated) that may run
`GET /api/operator/reconciliation`.

## Docs

- [Vision](docs/vision.md) — problem, goals, scope and non-goals
- [User stories](docs/user-stories.md) — acceptance criteria for every feature
- [Architecture](docs/architecture.md) — layers, the ledger, where each guarantee lives
- [Decisions](docs/adr/) — ADRs for every hard-to-reverse choice
- [Repository rules](CLAUDE.md) — how work is done here
