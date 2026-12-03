# ADR-0001: Use Java 25, Spring Boot 4 and PostgreSQL

- **Status:** accepted
- **Date:** 2026-12-02

## Context

Abacus moves money, so correctness under concurrency matters more than anything else.
It needs real transactions, row-level locks and constraints the database enforces on its
own. The stack should also be one that teams building payment and banking systems use.

## Decision

- **Java 25 (LTS)** with records and sealed types for the domain model.
- **Spring Boot 4**: Spring MVC for the REST API, Spring Data JPA for persistence,
  Spring Security for authentication (M3).
- **PostgreSQL** as the only data store, with **Flyway** migrations.
- **Maven** with the wrapper, so the build needs nothing installed but a JDK.
- **JUnit 5, AssertJ, ArchUnit and Testcontainers** for tests.
- **Spotless with Palantir Java Format** for formatting.

## Alternatives considered

| Option                    | Why not                                                                 |
| ------------------------- | ----------------------------------------------------------------------- |
| Kotlin                    | Fine choice, but Java is what most teams in this domain hire for.       |
| Gradle                    | Equally capable; Maven's fixed lifecycle keeps the build easier to read. |
| Plain JDBC (`JdbcClient`) | Clearer SQL, but JPA is the standard; locking queries stay explicit anyway. |
| H2 for tests              | Different locking and constraint behaviour; the tests that matter would lie. |

## Consequences

- Integration tests need Docker (Testcontainers), locally and in CI.
- JPA entities live only in `infrastructure`; the domain stays plain Java and is mapped
  explicitly, which costs some boilerplate but keeps R1 true.
