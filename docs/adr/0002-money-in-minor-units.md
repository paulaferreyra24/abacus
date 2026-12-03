# ADR-0002: Represent money as minor units in a `long` with its currency

- **Status:** accepted
- **Date:** 2026-12-02

## Context

`0.1 + 0.2` is not `0.3` in floating point. A wallet that loses or invents a cent per
operation is broken. Amounts also have no meaning without their currency: adding ARS to
USD must be impossible, not just unlikely.

## Decision

- A `Money` value object holds an amount in **minor units** (cents) as a `long` and a
  `Currency`. 1,234.56 ARS is `Money(123456, ARS)`.
- Arithmetic is only available on `Money` and uses `Math.addExact` / `subtractExact`, so an
  overflow throws instead of wrapping around.
- Operations on two different currencies throw.
- Decimal text (`"1234.56"`) is parsed and formatted only at the edges (API and CSV), with
  exactly two decimals for ARS; more decimals are rejected, never rounded.
- In PostgreSQL, amounts are `BIGINT` columns with the currency in a `TEXT` column checked
  against `^[A-Z]{3}$`.
- `double`, `float` and `BigDecimal` arithmetic are not allowed outside `Money` (R5).

## Alternatives considered

| Option                 | Why not                                                                 |
| ---------------------- | ----------------------------------------------------------------------- |
| `double`               | Binary floating point cannot represent most decimal amounts exactly.   |
| `BigDecimal` everywhere | Exact, but scale and rounding mode must be right at every call site; `equals` treats `1.0` and `1.00` as different. |
| JSR 354 (Moneta)       | A large dependency for one currency and no exchange rates.             |
| `NUMERIC(19,2)` in SQL | Works, but the code would still need a safe type; `BIGINT` maps 1:1.    |

## Consequences

- Maximum amount is about 92 quadrillion ARS — far beyond any limit we set.
- Adding a currency with three decimals (or none) means adding its scale to `Currency`.
- The API sends amounts as strings (`"1234.56"`), never JSON numbers, so no client
  parses them as floating point.
