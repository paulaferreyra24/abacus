# CLAUDE.md — Repository rules

Short, normative summary of how work is done here. It applies to people and agents alike.
Longer explanations live in [`docs/`](docs/). Where a rule says _enforced_, a tool in CI
blocks it; everything else is a convention checked in review.

> **Language.** Code, comments, docs, commit messages and branch names are in **English**.

---

## 1. What this is

**Abacus** — a digital wallet built on a double-entry ledger. Users top up money, send it
to other users by alias and see every movement. The system guarantees that money is never
created or lost, that a retried transfer moves money exactly once, and that no balance goes
negative, even under concurrent requests.

- Scope and non-goals: [`docs/vision.md`](docs/vision.md)
- User stories with acceptance criteria: [`docs/user-stories.md`](docs/user-stories.md)
- Milestones: [`docs/roadmap.md`](docs/roadmap.md)

## 2. Architecture

Hexagonal (ports and adapters). Full reference: [`docs/architecture.md`](docs/architecture.md).

```
backend/src/main/java/dev/abacus/
├── domain/          # pure rules: money, ledger transactions, transfer and balance rules
├── application/     # use cases + port interfaces they need
├── infrastructure/  # adapters: JPA persistence, clock, id generation
└── api/             # Spring MVC controllers, DTOs, error mapping, security
frontend/            # Angular web app: core/ (API, session, drafts), pages/, shared/
```

| #      | Rule                                                                                     | Enforced       |
| ------ | ---------------------------------------------------------------------------------------- | -------------- |
| **R1** | `domain` depends on nothing but the JDK: no Spring, no Jakarta, no other layer           | ArchUnit       |
| **R2** | `application` never depends on `infrastructure` or `api`, and not on Spring Web or JPA   | ArchUnit       |
| **R3** | `infrastructure` never depends on `api`                                                  | ArchUnit       |
| **R4** | Domain code takes time as a parameter (`Instant now`); it never reads the clock          | ArchUnit       |
| **R5** | Money is `Money` (minor units as `long` + currency). Never `double`, `float` or `BigDecimal` arithmetic outside `Money` | ArchUnit + review |
| **R6** | Ledger entries are append-only. A correction is a new transaction, never an UPDATE or DELETE | DB trigger + tests |

Why: the guarantees a wallet makes — balanced books, no double spending, no lost cents —
are rules, not plumbing. Keeping them in plain Java makes each one testable in milliseconds,
and the database constraints are a second line of defence, not the first.

## 3. Code standards

- Java 25, Spring Boot 4. Domain objects are `record`s or final classes; state changes return new values.
- Times are `Instant` (UTC). `LocalDateTime` is not used for stored or compared times.
- No `null` across layer boundaries: use `Optional` for "may be absent" results.
- Errors the user can cause are domain exceptions mapped to RFC 9457 `ProblemDetail` responses.
- Limits and thresholds live in `domain` constants, never inlined in controllers or SQL.
- Spotless (Palantir Java Format) decides style; review does not. Compiler warnings fail the build.

## 4. Tests

- Unit tests for every rule in `domain` and every use case (with in-memory fakes of the ports).
- Integration tests (`*IT.java`) run against a real PostgreSQL through Testcontainers.
- Every guarantee in §1 has a test that tries to break it (concurrency, retries, invariants).
- A bug fix starts with a failing test that reproduces it.

## 5. Git workflow

- `main` = released. `develop` = integration. Short branches off `develop`:
  `feat/<area>-<what>`, `fix/<area>-<what>`, `docs/<what>`, `chore/<what>`.
- Never commit directly to `main` or `develop`; merge through a Pull Request with CI green.
- **Conventional Commits**: `type(scope): imperative summary`.
  Scopes: `domain`, `app`, `infra`, `api`, `web`, `docs`, `ci`, `build`.

## 6. Decisions

Hard-to-reverse choices get an ADR in [`docs/adr/`](docs/adr/) from `0000-template.md`.
An accepted ADR is not reopened in review; a new ADR supersedes it.

## 7. Definition of done

- [ ] Acceptance criteria met and checked by running the system, not only the tests
- [ ] `./mvnw verify` passes in `backend/` (format, compile, architecture rules, unit and integration tests)
- [ ] `npm run check` passes in `frontend/` (format, lint, unit tests, build)
- [ ] Docs and ADRs updated if behaviour, architecture or a decision changed
