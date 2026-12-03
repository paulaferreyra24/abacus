# ADR-0006: Authenticate with Argon2id passwords and short-lived signed JWTs

- **Status:** accepted
- **Date:** 2026-12-02

## Context

Until M2 any caller could move money from any wallet by knowing its id. Sign-in must prove
who the caller is, every money endpoint must check that the wallet is theirs, and a stolen
password database or a password-guessing script must not be enough to take money.

## Decision

- **Passwords** are hashed with **Argon2id** (Spring Security's encoder, memory-hard), never
  stored or logged in clear. Minimum 10 characters, maximum 128.
- **Sign-in** returns an **access token**: a JWT signed with HMAC-SHA256, valid for one hour,
  with the user id as `sub` and the wallet id as a `wallet` claim. The API validates it with
  Spring Security's OAuth2 resource server; no session is kept on the server.
- **Ownership** is checked in the application layer: every use case receives the `Caller`
  and refuses a wallet that is not theirs with the same 404 as a wallet that does not exist,
  so ids cannot be probed.
- **Sign-in throttling**: after 5 failed sign-ins for an email within 15 minutes, that
  email is locked for 15 minutes from the last failure (429 with `Retry-After`). The rule is a
  pure domain function over the recorded attempts; attempts for unknown emails are recorded
  too, so locking does not reveal which emails exist.
- **No enumeration at sign-in**: an unknown email and a wrong password give the same 401, and
  an unknown email still pays the cost of one Argon2id check so timing does not tell them apart.
  Sign-up does say when an email is taken (409): a deliberate trade-off for a clear sign-up.
- The signing secret comes from `ABACUS_JWT_SECRET` (at least 32 bytes). The default in
  `application.properties` is for local development only and is logged as a warning.

## Alternatives considered

| Option                                 | Why not                                                         |
| -------------------------------------- | --------------------------------------------------------------- |
| Opaque session tokens in the database  | Revocable at once (Pulso does this), but every request reads the database. A one-hour JWT is the trade-off chosen here; revocation can come with refresh tokens. |
| BCrypt                                 | Fine, but not memory-hard; Argon2id is the current OWASP first choice. |
| Asymmetric keys (RS256)                | Only useful when other services verify tokens; one service signs and verifies. |
| Lock the account instead of the email  | Same effect for existing users, but it would answer differently for unknown emails. |

## Consequences

- Signing out is client-side: a token stays valid until it expires (at most one hour).
- Rotating the secret signs everyone out.
- Anyone can keep an email locked by failing on purpose; that costs the owner 15 minutes,
  not money. A per-IP limit can be added in front later.
