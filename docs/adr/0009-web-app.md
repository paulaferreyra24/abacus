# ADR-0009: Build the web app as an Angular SPA on the same origin as the API

- **Status:** accepted
- **Date:** 2026-12-03

## Context

Account holders need a web app (US-11): sign up and in, see their balance and history, send
money after checking who receives it, refund what they received and download statements. The
API already does all of it with bearer tokens. The web app has to keep two promises the API
cannot keep alone: a token stolen from the page must be hard to get, and a double click or a
refresh while sending must never send twice (US-11 AC4).

## Decision

- **Angular 22** with standalone components, signals and zoneless change detection, TypeScript
  in strict mode with strict templates. No UI component library: a few CSS variables and
  semantic HTML are enough for six screens and keep the bundle small.
- **Same origin as the API.** In development `ng serve` proxies `/api` to Spring Boot; in
  production a reverse proxy serves both (decided with the deploy, 1.0). The API therefore needs
  no CORS rules and the token is never sent to another origin.
- **The token lives in `sessionStorage`**, not `localStorage`: it survives a refresh but not
  closing the tab, and is not shared with other tabs. One HTTP interceptor adds it to `/api`
  requests only. A 401 or an expired token signs the user out and sends them to sign in. Sign
  out forgets the token; the API is stateless, so the token itself stays valid until it expires
  (at most one hour, ADR-0006).
- **One idempotency key per intended movement.** When the user reaches the confirmation step,
  the app creates a UUID and stores it with the draft (recipient, amount, description) in
  `sessionStorage`. Every attempt to send that draft — a second click, a retry after a network
  error, the same screen after a refresh — uses that key, so the API returns the original
  transfer instead of making a new one (ADR-0005). The draft is forgotten only after the API
  confirms it. Refunds work the same way.
- **Amounts stay strings.** The app checks the format (`123.45`) before sending and formats
  for display by inserting thousands separators into the string; it never turns money into a
  JavaScript number (ADR-0002).
- **Errors come from the API.** Problem details are shown by their `code`, with a short message
  per code; the API remains the only place where rules are decided.
- **Tests:** Vitest unit tests for services and components with Angular's HTTP testing
  utilities; the full flow is checked by running the app against the real API.

## Alternatives considered

| Option | Why not |
| ------ | ------- |
| React or Next.js | Already shown in another project; Java + Angular is the common pairing in banking and fintech teams. |
| Token in `localStorage` | Readable by any script on the origin and shared by every tab, for as long as it is valid. |
| Token in an HttpOnly cookie | Safest against XSS, but needs cookie sessions, CSRF protection and a refresh flow in the API: a later change if the app grows. |
| New idempotency key per click | A double click or a retry after a timeout would send twice: exactly what AC4 forbids. |
| Disable the button only | Stops double clicks but not a refresh or a retry after a lost response. |

## Consequences

- The frontend has its own build (`npm run check`) and CI job.
- A page left open longer than the token's hour asks the user to sign in again.
- Closing the tab during a send loses the draft; reopening and sending again is a new transfer
  by design, because the user decided again.
