# ADR-0008: Build statements and reconciliation from the ledger alone

- **Status:** accepted
- **Date:** 2026-12-03

## Context

Two features read the whole ledger rather than one movement: the monthly statement an account
holder downloads (US-08) and the reconciliation an operator runs (US-10). Both must agree with
the ledger by construction, and both raise questions the rest of the system does not: which
time zone a "month" is in, how a CSV can be opened safely in a spreadsheet, and who an
operator is.

## Decision

### Statements

- A month is a calendar month in **America/Argentina/Buenos_Aires**, the time zone of the
  people who use ARS wallets. It runs from the first day at 00:00 local time (inclusive) to
  the first day of the next month (exclusive). Times are still stored in UTC; the zone only
  sets the boundaries and how dates are printed.
- The opening balance is the `balance_after` of the account's last entry before the month,
  or zero. Each line carries its own `balance_after`. The domain (`Statement`) checks that
  every line continues from the previous balance and that opening + movements = closing, so a
  statement that does not add up is never produced.
- The current month can be downloaded and closes at the moment it is requested. Future months
  are refused with `invalid-period`.
- The file is RFC 4180 CSV in UTF-8 with a header row, one row for the opening balance, one
  per movement (oldest first) and one for the closing balance. Amounts use a dot and two
  decimals, as everywhere in the API. **Text that starts with `=`, `+`, `-`, `@`, a tab or a
  carriage return gets a leading `'`**, so a description cannot run as a spreadsheet formula
  (CSV injection).

### Reconciliation

- It checks, per currency, that all entries sum to zero; and per account, that the stored
  balance equals the sum of its entries and the `balance_after` of its last entry.
- The facts are read in one **REPEATABLE READ** transaction, so a transfer committing halfway
  through cannot show up as a false discrepancy. The domain (`Reconciliation`) turns the facts
  into a report: when it ran, how many accounts it checked and every discrepancy, or none.
- It runs on demand at `GET /api/operator/reconciliation` and every night on a schedule
  (`abacus.reconciliation.cron`), which logs an error for each discrepancy.

### Operators

- An operator is a user whose email is listed in `abacus.operators` (comma separated, empty by
  default). Sign-in and sign-up add `"roles": ["operator"]` to their token.
- The use case checks the role (`Caller.requireOperator`), like ownership (ADR-0006). Anyone
  else gets 403 `forbidden`: the endpoint's existence is not a secret.

## Alternatives considered

| Option | Why not |
| ------ | ------- |
| Months in UTC | A transfer at 22:00 on the 31st in Buenos Aires would appear in next month's statement. |
| Opening balance from summing every earlier entry | Correct but slower as history grows; `balance_after` gives the same number, and reconciliation checks that it is right. |
| Reconcile only the accounts that changed | Faster, but a bug that changed a balance without an entry is exactly what must be found. |
| Operator role in a database column | Needs an admin UI or a manual UPDATE to grant it; a config list is enough for one operator team and is visible in deployment settings. |

## Consequences

- Statements for closed months never change, because the entries they are built from never
  change (R6).
- Reconciliation reads every account; at a few million accounts it should stream and run on a
  replica. That is far beyond 1.0.
- Removing an email from `abacus.operators` takes effect at that user's next sign-in; tokens
  already issued keep the role until they expire (at most one hour).
