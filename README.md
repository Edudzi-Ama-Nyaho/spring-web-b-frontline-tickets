# Frontline Tickets: Events API

The Spring Boot API that Frontline Tickets' website uses to list events and the ticket types on
sale. This version adds **claiming a ticket**: safe when a buyer's connection drops and the request
is sent again, and a clear refusal when a ticket type is sold out. The design, with every decision
and its cost, is in `DESIGN.md`.

## Summary, most important first

1. **A retry never creates a second ticket.** The client sends an `Idempotency-Key` header (a UUID
   made once per purchase). Sending the same request again returns the ticket already issued, with
   200, never a new one (DESIGN.md D3 to D5).
2. **A ticket type is never oversold.** The capacity check and the sold count are one atomic step:
   40 buyers at once on 5 places get exactly 5 tickets and 35 sold-out refusals (D6).
3. **The existing endpoints behave exactly as before.** The 12 given tests pass unchanged. The
   OpenAPI description now lists the codes each endpoint really returns; compared with the
   baseline, the existing paths differ in documentation only (D10).
4. **The improvement: a live sales view.** Places left per ticket type, for the website, and sales
   and revenue per event, for the founder (D9).
5. **Ready for ticket tiers** without a rewrite (D8; see "How to extend it").
6. **Every ticket is kept**, readable by ID and by buyer email, even after its event is deleted
   (D7).

## What you need

- **JDK 21 or later.** Check with `java -version`. The project compiles for Java 21
  (`java.version` in `pom.xml`).
- **Maven**, or an IDE that runs Maven (IntelliJ IDEA's Maven panel runs the same goals).

Data is held in memory: nothing to install, and a restart starts from the sample data.

## Run it, in this order

1. **Run the tests:** `mvn test`. In IntelliJ: Maven panel, Lifecycle, `test`.
   Success: `Tests run: 54, Failures: 0, Errors: 0, Skipped: 0` and `BUILD SUCCESS`.
2. **Start the API:** `mvn spring-boot:run`, or run `TicketsApiApplication`.
   Success: a log line containing `Started TicketsApiApplication`.
3. **Open the API description:** `http://localhost:8080/swagger-ui.html`.
   Success: the title "Frontline Tickets API 1.0" and four groups: Events, Ticket types, Tickets,
   Sales.
4. **Claim a ticket.** In Swagger, open the Tickets group, then "Claim one ticket of a ticket
   type", and press "Try it out". Use event `2`, ticket type `3` (the sample "Conference pass",
   5 places at 300.00), a new UUID as the `Idempotency-Key`, and the body
   `{"buyerEmail": "ama@example.com"}`.
   Success: 201, the ticket, and a `Location` header.
   To make a UUID in PowerShell:
   `[guid]::NewGuid()`
5. **Send exactly the same request again.**
   Success: 200 and the same ticket `id`. No second ticket exists.
6. **Same key, another email** (`kofi@example.com`).
   Success: 422; the key belongs to a different request.
7. **Check the sales view:** `GET /api/events/2/ticket-types/3/availability`.
   Success: `capacity` 5, `issued` 1, `placesLeft` 4, `soldOut` false.
   Then `GET /api/events/2/sales`. Success: `totalIssued` 1, `totalRevenue` 300 (Swagger shows
   numbers without trailing zeros).

## The endpoints

The ten existing endpoints are unchanged.

| Method | Path | What it does |
| --- | --- | --- |
| GET | `/api/events` | List the events |
| GET | `/api/events/{id}` | Fetch one event |
| POST | `/api/events` | Add an event |
| PUT | `/api/events/{id}` | Change an event |
| DELETE | `/api/events/{id}` | Remove an event |
| GET | `/api/events/{eventId}/ticket-types` | List an event's ticket types |
| GET | `/api/events/{eventId}/ticket-types/{id}` | Fetch one ticket type |
| POST | `/api/events/{eventId}/ticket-types` | Add a ticket type |
| PUT | `/api/events/{eventId}/ticket-types/{id}` | Change a ticket type |
| DELETE | `/api/events/{eventId}/ticket-types/{id}` | Remove a ticket type |

New:

| Method | Path | What it does |
| --- | --- | --- |
| POST | `/api/events/{eventId}/ticket-types/{ticketTypeId}/tickets` | Claim one ticket |
| GET | `/api/tickets/{ticketId}` | Fetch one ticket |
| GET | `/api/tickets?buyerEmail=` | Internal: a buyer's tickets, for disputes |
| GET | `/api/events/{eventId}/ticket-types/{ticketTypeId}/availability` | Places left |
| GET | `/api/events/{eventId}/sales` | Sales and revenue per ticket type |

Claiming a ticket answers 201 (issued), 200 (a retry), 400 (key missing or not a UUID, or an
invalid email), 404 (unknown event or ticket type), 409 (sold out) or 422 (the key was used for a
different request). Every one of these errors uses the starter's `ApiError` body (one exception:
DESIGN.md section 9). Why each code is right:
DESIGN.md section 4 and D4.

## The tests

54 tests: the 12 given tests, unchanged, and 42 new ones.

| Class | Tests | What it checks |
| --- | --- | --- |
| `EventApiTest`, `TicketTypeApiTest` | 12 | The given tests: the existing endpoints |
| `TicketApiTest` | 27 | Issue, retry, every error code, reads, the buyer lookup, capacity cuts |
| `TicketConcurrencyTest` | 3 | 40 threads: one key; many keys on 5 places; one key, two types |
| `SalesApiTest` | 11 | Availability and event sales, including a price edit and a deleted type |
| `TicketRepositoryTest` | 1 | A capacity cut at the instant it is read: at most one ticket past |

**CI:** GitHub Actions (`.github/workflows/ci.yml`) runs `mvn test` with JDK 21 on every push to
any branch and on every pull request to `main`.

The retry tests: `retryWithTheSameKeyReturns200AndTheSameTicket`, `retryDoesNotIssueASecondTicket`
and `simultaneousRequestsWithOneKeyIssueOneTicket`. The no-overselling test:
`simultaneousRequestsWithDifferentKeysIssueExactlyTheCapacity`.

**Not covered:**
- A delete of the event or ticket type in the same instant as a claim (D6). The window is too
  narrow to hit on purpose, so a test with threads would pass or fail by luck.
- Restarts (data is in memory) and speed with very many tickets (DESIGN.md section 9).

## How to extend it

**Ticket tiers** (standard, VIP, each with its own places and price), DESIGN.md D8:
- **If a tier is just another ticket type**, nothing changes: create it with the existing
  ticket-type endpoints.
- **If a tier sits inside a ticket type**, two private methods in `TicketService` change:
  `soldCountKey` (what the sold count is counted against) and `placeOnSale` (where the places and
  price come from). Added alongside: a `Tier` enum, an optional `tier` in the claim request
  (missing means standard, so today's clients keep working), a `tier` on the ticket, and endpoints
  to set each tier's places and price. The retry rules, the atomic step, the status codes and the
  controller stay as they are.

## Files

The untouched starter is the repository's first commit, "Add the untouched Frontline Tickets
starter" (`git log --reverse` lists it first), so the original can be checked out and run beside
this version, and a diff against it shows every change.

| Where | What |
| --- | --- |
| `DESIGN.md` | The design: resource model, endpoints, status codes, decisions D1 to D10, limits |
| `evidence/` | Captured output that backs the claims here; see `evidence/README.md` |
| `controller/` | `TicketController`, `SalesController` new; the other two the starter's |
| `service/` | `TicketService` (retry and sold-out rules) and `SalesService` are new |
| `repository/TicketRepository.java` | The two atomic steps: one ticket per key; the sold count |
| `model/Ticket.java`, `dto/` | The ticket and the request and response bodies |
| `web/GlobalExceptionHandler.java` | The starter's handler, with three new error cases added |
| `config/` | The clock (fixed in tests) and the OpenAPI title |
| `.github/workflows/ci.yml` | CI: runs the tests on every push and pull request |

Java packages are under `src/main/java/com/frontline/tickets/`.

## Known limits

The full list, with reasons, is DESIGN.md section 9. In short: data lives in memory in one running
copy; there is no authentication, so the buyer lookup is internal, for the support team, and must
not be reachable from the public website; the buyer lookup and the event sales view read every
ticket, so they slow as tickets grow; and retries and refusals are logged, not stored.

Kept from the starter on purpose (DESIGN.md section 9): its dependencies, which a scan flagged as
vulnerable, are not upgraded; a body that is not valid JSON gets Spring Boot's default error, not
`ApiError`; and its own code style is left as written. Changing any of these could change how the
existing endpoints behave.
