# DESIGN.md: claim a ticket (Frontline Tickets)

The API design for the new ticket feature, written before any code change. Decisions are numbered
D1 to D10 so other documents can refer to them. Section 8 lists what changed after the design
review on 17 Dec 2026. D10 was added during the build, on 18 Dec 2026.

## Summary, most important first

1. **A retry never creates a second ticket:** an `Idempotency-Key` header, and a retry gets the
   stored ticket with 200 (D3 to D5).
2. **A ticket type is never oversold:** the capacity check and the sold count are one atomic step
   (D6).
3. **The existing endpoints behave exactly as before;** the OpenAPI description now lists their
   real codes, a documentation-only change (D10).
4. **The improvement: a live sales view** of places left and revenue (D9).
5. **Ready for ticket tiers** without a rewrite (D8).
6. **Every ticket is kept**, readable by ID and by buyer email (D7).

## 1. The feature

The starter is Frontline Tickets' catalogue: events and the ticket types on sale. This feature adds
the ticket desk. A buyer claims one ticket of a chosen ticket type; the API issues it, refuses
clearly when that ticket type is sold out, and never issues a second ticket when the same request
arrives twice. Issued tickets are never deleted and stand on their own, so a disputed purchase can
always be reconstructed, even after its event is removed. The existing endpoints and their 12
tests stay exactly as they are.

## 2. Resource model

A **ticket type** (existing) is a kind of ticket on sale, with a price and a capacity.
A **ticket** (new) is one issued place: it uses one place of one ticket type's capacity.

| Field | Type | Comes from |
| --- | --- | --- |
| `id` | UUID | made by the server |
| `eventId`, `ticketTypeId` | Long | the path |
| `ticketTypeName`, `price` | String, BigDecimal | copied from the ticket type at issue |
| `buyerEmail` | String | the request body, trimmed and stored in lower case |
| `issuedAt` | Instant | set by the server |
| `idempotencyKey` | UUID | the `Idempotency-Key` header; stored, never returned |

**Request body:** `{"buyerEmail": "ama@example.com"}`. Required, a valid email address, at most 254
characters. One request is one ticket: a buyer who wants two sends two requests, each with its own
key.

**Response body:** every field above except `idempotencyKey`.

In code, `Ticket` is a Java record, unlike the starter's `Event` and `TicketType` classes: a
ticket is never edited after it is issued, so it has no setters.

The name and price are copied because a ticket type can be edited at any time
(`TicketTypeService.update` replaces the whole object). With the copy, a ticket needs nothing else
to be read: it stands alone even after its ticket type or event is deleted.

## 3. Endpoints

| Verb | URI | Purpose |
| --- | --- | --- |
| POST | `/api/events/{eventId}/ticket-types/{ticketTypeId}/tickets` | claim a ticket |
| GET | `/api/tickets/{ticketId}` | read one ticket |
| GET | `/api/tickets?buyerEmail={email}` | internal: a buyer's tickets, for disputes |
| GET | `/api/events/{eventId}/ticket-types/{ticketTypeId}/availability` | places left (D9) |
| GET | `/api/events/{eventId}/sales` | sales and revenue per ticket type (D9) |

The POST needs the header `Idempotency-Key`, a UUID the client makes once per purchase and sends
again on every retry. A ticket is read at `/api/tickets/{ticketId}` rather than under its event,
so it can still be read after the event or ticket type is deleted; the `Location` of a 201 points
there.

## 4. Status codes

| Request | Outcome | Code |
| --- | --- | --- |
| POST ticket | First request: ticket issued | 201, the ticket, `Location` |
| POST ticket | Retry: same key, same request | 200, the stored ticket, the same `Location` |
| POST ticket | Ticket type sold out | 409 |
| POST ticket | Unknown event or ticket type, or a ticket type of another event | 404 |
| POST ticket | Invalid body | 400, with field-level detail |
| POST ticket | `Idempotency-Key` missing or not a UUID | 400, with field-level detail |
| POST ticket | Same key, different request | 422 (Unprocessable Content) |
| GET one ticket | Found / not found | 200 / 404 |
| GET by buyer | Found any, or none | 200, a list (empty if none) |
| GET by buyer | `buyerEmail` missing or not an email | 400, with field-level detail |
| GET availability | Found / unknown event or ticket type | 200 / 404 |
| GET sales | Found / unknown event | 200 / 404 |

Every error uses the starter's existing error body, `ApiError` (timestamp, status, error,
message, fields). No second error format is added. The one exception, a body that is not valid
JSON, is inherited from the starter (section 9).

## 5. Decisions

**D1. A ticket belongs to a ticket type.** Capacity lives on the ticket type, and every ticket type
already belongs to one event, so the event stays in the POST path. "Sold out" then means one ticket
type's issued tickets against its own capacity. Pointing the ticket at the event was rejected:
event 1 has two ticket types, so the server would have to guess which one the buyer meant. Cost: a
three-level URI. The brief says a buyer "claims a ticket for an event"; the event is still named in
the path.

**D2. POST to a tickets collection.** This follows the starter's own pattern: POST to a collection,
the server makes the ID, 201 with `Location`. PUT to a URI with a client-made ID was rejected: the
client would invent resource IDs, which the starter never does, and a second PUT with a different
body would replace the ticket.

**D3. Retry safety: an `Idempotency-Key` header, stored on the ticket.** A URI names a resource; the
key names one attempt to send a request, so it travels in a header. The client makes it, because a
retry is a new request: a key made by the server would come back in the very response that got
lost. Tickets are kept for history anyway, so the key is stored on the ticket: no separate store
and no expiry. Cost: memory grows with every ticket, the same growth the history needs. A request
without a valid key is refused (400), so no ticket is ever issued without retry protection.

**D4. Status codes** (section 4). A retry gets 200 and its ticket, not an error: an error would make
the buyer try again with a new key and buy twice. Sold out is 409 because the request is valid but
conflicts with the ticket type's current state; 422, 410 and 400 were rejected. Same key with a
different request is 422, following the draft standard for this header, so a client can tell it
from sold out by the status code alone rather than by reading the message.

**D5. What happens when the same request arrives twice.** The case it exists for:

```mermaid
sequenceDiagram
    participant B as Browser
    participant A as Tickets API
    B->>A: POST ticket, key K
    A->>A: K not stored, a place left, issue the ticket
    A--xB: 201 lost on the way
    Note over B: times out, sends the same request again
    B->>A: POST ticket, key K
    A->>A: K stored, same request
    A-->>B: 200, the same ticket
```

**The same request** means the same event, the same ticket type and the same buyer email, after
the email is trimmed and lower-cased, so `Ama@example.com` and `ama@example.com` are one buyer.

The ticket service checks in this order:

1. The key is present and a UUID, and the body is valid. If not: 400.
2. Look up the key.
   - Found, same request: 200 with the stored ticket, even if the event or ticket type has since
     been deleted. Nothing is saved.
   - Found, different request: 422. Nothing is saved.
   - Not found: go on.
3. The event and ticket type exist, and the ticket type belongs to the event. If not: 404.
4. The ticket type has a place left. If not: 409. Nothing is saved.
5. Save the ticket with its key and the copied name and price: 201.

```mermaid
flowchart TD
    A["POST ticket"] --> B(["Key and body valid?"])
    B -->|no| R400["400"]
    B -->|yes| K(["Key stored?"])
    K -->|"same request"| R200["200, the stored ticket"]
    K -->|"different request"| R422["422"]
    K -->|no| E(["Event and type exist?"])
    E -->|no| R404["404"]
    E -->|yes| S(["Place left?"])
    S -->|no| R409["409, nothing saved"]
    S -->|yes| R201["Save ticket and key: 201"]
```

| After | First request | Second request, same key and body |
| --- | --- | --- |
| Tickets stored | 1 | still 1 |
| Places used | 1 | still 1 |
| Response | 201, the ticket, `Location` | 200, the same ticket, the same `Location` |

The key is checked before the existence and sold-out checks, so a buyer whose request took the
last place, or whose event was deleted afterwards, still gets the ticket on retry. A retry of a
refused request finds no key, because nothing was saved, and is checked again as a new request.

**D6. Two requests at the same moment: atomic map operations.** Checking and saving in two
separate steps lets a second request slip in between: two buyers both see one place left, or a
retry arrives while the first request is still running. Steps 2 to 5 of D5 therefore run as one
indivisible step, made of two atomic map operations in the ticket repository:

- **Tickets by key.** Tickets are stored in a map by idempotency key and created inside
  `computeIfAbsent` for that key. A second request with the same key waits, then finds the ticket.
- **Sold count by ticket type.** A second map holds, for each ticket type, how many tickets have
  been issued. Inside the key's step, the count is raised with `compute`, and **the capacity is
  read inside that same `compute`**, so it is the capacity at that moment. If no place is left, the
  step throws: neither map changes and the response is 409.

```mermaid
sequenceDiagram
    participant Ama
    participant Kofi
    participant S as Early bird sold count (49 of 50)
    Ama->>S: take a place
    Kofi->>S: take a place
    Note over S: one step at a time, Kofi waits for Ama's step to end
    S-->>Ama: taken, 50 of 50: 201
    S-->>Kofi: none left: 409
```

The details that keep it correct:

- **The count is raised last.** The ticket is built first; raising the count is the last action
  that can fail. If it fails (sold out), nothing has been stored, so a refused request never uses a
  place. After it succeeds, the ticket is added to an index by ticket ID, which cannot be refused.
- **One lock order.** The only code that nests the two maps takes the key's entry, then the sold
  count. No code takes them the other way round: availability and the lookups read with plain
  reads, never `compute`. So the nesting cannot deadlock.
- **A capacity change at the same moment.** The existing PUT on a ticket type does not take part in
  this step, and it must not change. A PUT that lands between the capacity read and the raise can
  let at most one in-flight ticket past a capacity that was just cut. Accepted. That instant is
  too narrow to hit on purpose with threads, so `TicketRepositoryTest` stages it instead: the
  capacity supplier cuts the capacity at the moment it is read. A cut made before a request is
  tested too.
- **Capacity cut below the tickets already issued.** Issued tickets stay; every new request gets
  409 until the capacity is raised above the number issued, and availability shows 0 places left.
- **A delete at the same moment.** The existence check and the save are not one step with a delete
  of the event or ticket type, because the existing DELETE endpoints cannot change. A ticket issued
  in that instant is kept and stays readable at `/api/tickets/{ticketId}`, like every other ticket
  of a deleted event. Accepted.
- **No overflow.** The sold count only rises while it is below the capacity, itself an `int`, so
  it cannot wrap. Prices and revenue are `BigDecimal`, and ticket IDs are UUIDs.

Rejected: a hand-written lock (locks are the last resort); a lock per ticket type (the same key on
two ticket types would slip through); an atomic counter alone (it stops overselling but not
duplicates); a single worker queue (it serialises every request, like one lock); pre-made seats
(capacity can change at any time through the existing PUT); a database (the starter has none).
Costs: the map still locks one entry internally while the step runs; it works only while the API
runs as one copy with data in memory; proving it needs tests that fire many requests at once.

**D7. Claim history: every issued ticket, kept for good.** A ticket is never deleted. Each one
holds the idempotency key, the buyer's email, when it was issued, and the name and price it was
sold at, so a dispute can be answered from the ticket alone: one ticket per key shows that a retry
never issued a second ticket. Tickets are found by ID or by buyer email (section 3), including
after their event or ticket type is deleted. Retries and refused requests are not stored; an
attempts log was considered and rejected, because the brief asks for the history of purchases, and
a purchase is an issued ticket. They are written to the application log instead (key and ticket
ID, never the email), so support can trace a retry while the app runs.

**D8. Ticket tiers: designed for, not built.** The founder plans tiers such as standard and VIP,
"each with its own capacity and price". They can arrive in one of two ways.

1. **A tier is another ticket type** ("VIP", 400.00, 20 places). The existing ticket-type endpoints
   already create it, and the ticket feature works unchanged.
2. **A tier sits inside a ticket type**: "Early bird" splits into standard (40 places at 100.00)
   and VIP (10 places at 180.00). This is the harder case, and the design is built for it.

For way 2, places and price come from the tier instead of the ticket type. In the ticket service,
one private method decides what the sold count is counted against (today the ticket type; then the
ticket type and tier), and one private method decides where capacity and price come from (today
the ticket type; then its tier). Those two methods change. Added, without changing anything that
exists: a `Tier` enum (fixed categories are an enum, never a string), an optional `tier` in the
ticket request (missing means `STANDARD`, so today's clients keep working), a `tier` on the ticket,
and endpoints to set each tier's capacity and price. The retry rules, the atomic step, the status
codes and the controller do not change.

Not built now: the business has not said which way it will choose, and way 2 would add a field to
the ticket-type responses, which would change the existing endpoints.

**D9. The improvement: a live sales view.** One feature, the same sales data at two levels:

- **Per ticket type, for the website:** `GET .../availability` returns the capacity, the number
  issued, the places left and whether it is sold out. The website can show "sold out" or "3 left"
  before the buyer presses buy, so fewer buyers reach a 409 and fewer requests are sent over a
  flaky connection only to be refused.
- **Per event, for the founder:** `GET /api/events/{eventId}/sales` returns, for each ticket type,
  the number issued, the places left, whether it is sold out, and the revenue, plus the event's
  totals. It shows what an event earned and which ticket types sell out.

The revenue adds up the prices copied onto the tickets (D7), so it stays correct after a price is
edited, and tickets of a deleted ticket type still count under their copied name. It counts the
tickets kept by D7 rather than reading the sold count from D6, because only the tickets carry the
names and prices it needs. It is read-only and on new routes, so no existing endpoint changes, and
it only reads, outside the atomic step. Cost: a snapshot, so a place shown as free can be taken a
moment later; the POST stays the authority and still answers 409. The event view reads every ticket,
like the buyer lookup (section 9).

Considered and rejected: a per-buyer limit (useful, but a new rule rather than a view for the
business); a buyer cancelling a ticket (with no authentication and an email lookup that returns
ticket IDs, anyone could cancel anyone's tickets); event cancellation (it changes how the existing
event endpoints behave); checking tickets at the door (a second concurrency problem for the time
left); an attempts log (rejected in D7).

**D10. The OpenAPI description matches what every endpoint really returns.** Springdoc cannot see
inside a method, so for the starter's endpoints it guessed "200 OK": creating an event is
documented as 200 but returns 201, a delete as 200 but returns 204, and no 400 or 404 is listed.
We added labels (`@Operation`, `@ApiResponses`) above those methods to correct the description.
No endpoint changed: the routes, method bodies and status codes are as the starter wrote them,
and the 12 given tests still pass unchanged. Cost: the existing paths in the final description
differ from the baseline, so the check in section 6 became "every difference is documentation
only". Considered and rejected: labelling only the new endpoints, which would leave the
description wrong for the endpoints that already exist.

## 6. What stays exactly as it is

The feature lives in new classes. The global handler gets entries for the feature's own new
exceptions only. The key and the buyer-email query are read as text and checked by the ticket
service, so the errors the existing endpoints return today (for example for `/api/events/abc`) do
not change. The 12 given tests run after every change, and the final OpenAPI description is
compared with the baseline: on existing paths, every difference must be documentation only (D10).
The given tests are not modified, so their wildcard imports are kept as the starter wrote them;
the feature's own files use explicit imports.

## 7. Test plan

| Area | Test | Expected |
| --- | --- | --- |
| Existing | The 12 given tests | all green after every change |
| Existing | `/v3/api-docs` against the baseline in `evidence/` | doc-only differences (D10) |
| Issue | First request | 201, `Location` to `/api/tickets/{id}`, body as section 2 |
| Retry | Same key and body again | 200, the same ticket; one ticket stored |
| Retry | Same key, email in other capitals or with spaces | 200, the same ticket |
| Retry | Same key after the event is deleted | 200, the stored ticket |
| Concurrency | Many threads, the same key, started together | one ticket; every response has it |
| Concurrency | Many threads, different keys, capacity K | exactly K tickets; the rest 409 |
| Concurrency | The same key on two ticket types at once | one 201, one 422; one ticket |
| Capacity | Issue 3, cut capacity to 2 by PUT, then a new request | 409; the 3 tickets remain |
| Errors | Key missing; key not a UUID | 400 with the key named in `fields` |
| Errors | Email missing, invalid, or over 254 characters | 400 with `buyerEmail` in `fields` |
| Errors | Unknown event; unknown ticket type; ticket type of another event | 404 |
| Errors | Sold out | 409, and the sold count is unchanged |
| Errors | Same key, different email | 422, and no ticket added |
| Read | Ticket by ID, also after its event is deleted; unknown ID | 200; 404 |
| Lookup | By buyer email: with tickets; with none; no parameter | 200 list; 200 empty list; 400 |
| Availability | After 2 of 5 issued; unknown ticket type | capacity 5, issued 2, left 3; 404 |
| Sales | 2 tickets at 100.00, then the price edited to 120.00 | revenue 200.00, not 240.00 |
| Sales | A ticket type sold out; another with no tickets | sold out true; issued 0, revenue 0.00 |
| Sales | Tickets of a ticket type that was then deleted; unknown event | still counted; 404 |

Concurrency tests start their threads together with a latch and wait for them to finish; none
relies on a `sleep`, so a slow machine cannot make them pass or fail by chance.

## 8. Changes after the design review (17 Dec 2026)

- A ticket stands alone: `GET /api/tickets/{ticketId}` replaces the GET under the ticket type, and
  a retry after its event is deleted now gets 200 with the stored ticket instead of 404.
- Added the buyer lookup, `GET /api/tickets?buyerEmail=`, for disputes.
- Defined the same request, with the email trimmed and lower-cased.
- D6 now says where the sold count lives, that capacity is read in the same step, what a capacity
  cut does, that the count is raised last, the lock order, and the accepted delete race.
- Added D7 (history), D8 (tiers), D9 (the improvement: a live sales view), the test plan and two
  known limits.

## 9. Known limits

- One running copy, data in memory: a restart empties issued tickets, as it already empties events.
- No authentication: a ticket shows the buyer's email, and anyone who knows an email can list that
  buyer's tickets. So the buyer lookup is **internal**, for the support team handling disputes, and
  must not be reachable from the public website; its OpenAPI entry says so. Authentication is not
  added here, because putting Spring Security in front of the API would change every existing
  endpoint. Ticket IDs are UUIDs, so a single ticket cannot be found by guessing; whoever holds a
  ticket's ID can read it, email included, like a booking reference.
- The ticket and request records print every field in `toString()`, the email included. The code
  never logs a ticket or a request: the log lines name only keys and IDs (D7).
- The buyer-email query is checked for a simple shape (text, `@`, text, a dot, text), not every
  rule of an email address; the request body uses Bean Validation's `@Email`.
- The buyer lookup reads every ticket, so it slows as tickets grow; an index by email is the next
  step if it does.
- A capacity cut that lands at the same instant as a request can let one ticket past it (D6).
- Retries and refused requests are logged, not stored, so a restart loses them (D7).
- The API has no event cancellation, so nothing tells a buyer that their event has been removed.

Inherited from the starter and kept as it is, because changing it could change how the existing
endpoints behave:
- **Dependencies:** on 17 Dec 2026, IntelliJ's dependency scan (Mend) flagged 20 vulnerable
  transitive dependencies under Spring Boot 4.1.2. Moving to a patched Boot release is a separate
  change, to be tested against the given tests. Open action, owner Edudzi Nyaho: upgrade on its own
  branch and pull request.
- **Malformed JSON:** a body that is not valid JSON is answered by Spring Boot's default error
  handling, not with `ApiError`, on every endpoint. The starter's handler has no case for it, and
  adding one would change the existing endpoints' error body.
- **Style:** the starter's controllers, services and handler keep their wildcard imports, lines over
  100 characters and one-letter names. The feature's own files follow the style rules.

Other findings from the hygiene check (18 Dec 2026) left as they are, and why:
- **Inherited from the starter:** besides the items above, the seed data in the repository
  constructors, `fields.put` keeping one error per field, `ApiError` nested in the handler, and
  `@DirtiesContext` restarting Spring for each given test. Changing them could change the existing
  endpoints or the given tests.
- **`SalesService` and `TicketService` use `TicketTypeService`,** not its repository, to reuse the
  starter's 404 rules rather than copy them.
- **The repository runs a supplier from the service** (`issueIfAbsent`, `takePlaceIfAvailable`):
  the check must run inside the atomic step (D6). The decision is written in the service.
- **"`ticketsById` is written outside the `computeIfAbsent` lock":** not so. `issueAndIndex` runs
  inside the function that `computeIfAbsent` runs, before the key's entry becomes visible.
- **The two maps and the full scans:** both maps are written in that one step; the scans and their
  cost are listed above.
- **The sales view counts stored tickets** rather than reading the sold count (D9), so it can show
  revenue and deleted ticket types. For a moment while a ticket is being issued, the two can differ
  by one.
- **Naming and structure opinions** (`calculateTotalRevenue`, `takePlaceIfAvailable`'s `Long` key,
  which is the tier seam from D8, `MONEY_SCALE`): kept as approved.
