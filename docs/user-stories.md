# User stories

Status: `todo` · `doing` · `done`. A story is `done` only when its acceptance criteria (AC)
were checked by running the system (CLAUDE.md §7); green tests alone mean `doing`.

Amounts are in ARS. Money is stored in cents (ADR-0002).

## Epic 1 — Accounts

### US-01 Open a wallet — `done`
As a new user, I want a wallet as soon as I sign up, so that I can receive money right away.

- AC1: Signing up creates one ARS account with balance 0.00.
- AC2: The account gets a unique alias of three lowercase words joined by dots (`river.lamp.seven`).
- AC3: I can change my alias once it is free; aliases are 6–30 characters, letters, digits and dots.

  _Verified by `AuthApiIT` and by hand with curl: sign-up returns a 0.00 wallet with a
  three-word alias; a free alias can be taken and is then used for transfers; a taken one gets 409._

### US-02 Sign up and sign in — `done`
As a user, I want to sign in with email and password, so that only I can move my money.

- AC1: I sign up with my name (2–60 characters), email and a password of at least 10 characters, stored as an Argon2id hash. An email already in use is rejected.
- AC2: Signing in returns an access token; every money endpoint rejects requests without one.
- AC3: I can only read and move money from my own account (another user's id returns 404).
- AC4: After 5 failed sign-ins in 15 minutes the email is locked for 15 minutes.
- AC5: Before sending, I can look up an alias and see the name of its owner (for US-11 AC3).

  _Verified by `AuthApiIT` and by hand with curl: every money endpoint answers 401 without a
  token, and also with a tampered, expired or foreign-issuer one; another user's wallet answers
  404 for reads, top-ups, transfers and alias changes; the sixth sign-in after five failures gets
  429 with `Retry-After`. Making failed attempts roll back makes the lockout test fail._

## Epic 2 — Moving money

### US-03 Top up — `done`
As an account holder, I want to add money to my wallet, so that I can send it later.

- AC1: A top-up moves money from the external funding account to mine in one transaction.
- AC2: The amount is greater than 0 and at most 1,000,000.00 per top-up.
- AC3: The top-up appears in my history with its own description.

### US-04 Send money — `done`
As an account holder, I want to send money to another person by alias, so that I can pay them.

- AC1: I give an alias, an amount and an optional description (up to 140 characters).
- AC2: If my balance is lower than the amount, nothing moves and I get a clear "insufficient funds" error.
- AC3: Sending to my own account, to an unknown alias or an amount of 0 is rejected.
- AC4: The transfer is one ledger transaction: my account is debited and the recipient's credited, or neither.

### US-05 Exactly-once transfers — `done`
As an account holder, I want a retried transfer to move money only once, so that a bad connection never charges me twice.

- AC1: Every transfer request carries an `Idempotency-Key` header; requests without it are rejected.
- AC2: Repeating a request with the same key returns the original result and moves no money.
- AC3: Reusing a key with a different amount, recipient or description is rejected with 422.
- AC4: Two simultaneous requests with the same key produce exactly one transfer.

  _Verified with 20 simultaneous requests sharing one key (`ConcurrencyIT`) and by hand with curl._

### US-06 Safe under concurrency — `done`
As an account holder, I want my balance to stay correct when several payments happen at once.

- AC1: Concurrent transfers from one account never leave it below zero.
- AC2: Every concurrent transfer either completes fully or not at all.
- AC3: Transfers between two accounts in opposite directions at the same time never deadlock the system.

  _Verified by `ConcurrencyIT`: 200 simultaneous 1.00 transfers from a 50.00 wallet produce exactly
  50 transfers; 200 opposite transfers finish with no deadlock. Removing the row lock makes both fail._

## Epic 3 — History

### US-07 Balance and history — `done`
As an account holder, I want to see my balance and movements, so that I know where my money went.

- AC1: The balance is shown with two decimals.
- AC2: History is newest first, 20 per page, and shows date, counterparty alias, description, signed amount and balance after the movement.
- AC3: History can be filtered by date range.

### US-08 Monthly statement — `done`
As an account holder, I want a statement for a month, so that I can keep my own records.

- AC1: A CSV with opening balance, every movement of the month and closing balance.
- AC2: Opening balance + sum of movements = closing balance.

  _Verified by `StatementApiIT` (a strict CSV reader checks AC2 on the downloaded file) and by
  hand: months are Buenos Aires calendar months (ADR-0008), and a description starting with `=`
  is written as text so a spreadsheet does not run it._

## Epic 4 — Corrections and audit

### US-09 Refund a transfer — `done`
As the recipient of a transfer, I want to refund it fully or partly, so that mistakes can be undone.

- AC1: A refund is a new transaction in the opposite direction linked to the original.
- AC2: The total refunded never exceeds the original amount.
- AC3: The original transfer and its entries are never modified.
- AC4: Refunds are possible for 30 days after the transfer.

  _Verified by `RefundApiIT`, `MoveMoneyTest` (the 30-day window) and `ConcurrencyIT`: 30
  simultaneous 5.00 refunds of a 50.00 transfer produce exactly 10. Reading the refunded total
  before the lock lets extra refunds through the domain, and the database trigger rejects them
  at commit (ADR-0007)._

### US-10 Reconciliation — `done`
As an operator, I want to check that the books balance, so that I find errors before users do.

- AC1: The sum of all ledger entries per currency is zero.
- AC2: Every account's stored balance equals the sum of its entries.
- AC3: The report lists every discrepancy found, or states that there are none, with the time it ran.

  _Verified by `ReconciliationApiIT` and by hand: changing a stored balance by 0.07 in SQL makes
  the operator's report list `balance-mismatch` and `last-entry-mismatch` for that account;
  account holders get 403. It also runs nightly and logs each discrepancy (ADR-0008)._

## Epic 5 — Web

### US-11 Web app — `done`
As an account holder, I want a web app, so that I can use my wallet without calling the API.

- AC1: Sign up, sign in and sign out.
- AC2: Home shows balance, alias and the latest movements.
- AC3: Send money with a confirmation step that shows the recipient's name before sending.
- AC4: A retried send (double click, refresh) never creates two transfers.

  _Verified by `send.spec.ts` and `auth.spec.ts`, and by hand in a browser against the real API:
  sign-up, top-up, a transfer whose confirmation showed the recipient's name, a double click
  that sent one request, and a transfer whose answer was dropped in the browser after the
  server had taken it — after a page refresh the app offered the same transfer, the retry came
  back as a replay and the balance moved once. A tampered token signs the user out with a
  "session ended" notice. Giving every click a new key makes the retry and refresh tests fail._

## Epic 6 — Release

### US-12 Try it without an account — `done`
As a visitor, I want to try Abacus without signing up, so that I can see how it works in a
minute.

- AC1: One click on the sign-in page opens a wallet of my own with money and a few movements:
  a top-up, transfers received and sent, and one I can refund.
- AC2: Every visitor gets their own wallet; nothing one visitor does shows up for another.
- AC3: The history is made with ordinary top-ups and transfers, so the books stay balanced and
  every other rule (refunds, limits, statements) applies to it.
- AC4: The app says the wallet is a demo and the money is not real.
- AC5: At most a set number of demo wallets are opened per hour (`ABACUS_DEMO_PER_HOUR`,
  default 60); past it the visitor is asked to try later. The demo exists only where
  `ABACUS_DEMO=true`.

  _Verified by `TryDemoTest` (balance, history, contacts made once, books balanced, hourly cap)
  and `DemoApiIT` (a demo wallet refunds and sends like any other; one visitor cannot see
  another's wallet), and in a browser on the production images behind Caddy: "Try the demo"
  opened a wallet with 5,985.60, five movements, two refundable transfers and the demo note;
  a second visitor got a different wallet. Off by default, where `POST /api/demo` is a 404._

