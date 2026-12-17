# DESIGN.md: claim a ticket (Frontline Tickets)

The API design for the new ticket feature, written before any code change. Decisions are numbered
D1 to D6 so other documents can refer to them.

## 1. The feature

The starter is Frontline Tickets' catalogue: events and the ticket types on sale. This feature adds
the ticket desk. A buyer claims one ticket of a chosen ticket type; the API issues it, refuses
clearly when that ticket type is sold out, and never issues a second ticket when the same request
arrives twice. Issued tickets are never deleted, so a disputed purchase can always be reconstructed.
The existing endpoints and their 12 tests stay exactly as they are.

## 2. Resource model

A **ticket type** (existing) is a kind of ticket on sale, with a price and a capacity.
A **ticket** (new) is one issued place: it uses one place of one ticket type's capacity.

| Field | Type | Comes from |
| --- | --- | --- |
| `id` | UUID | made by the server |
| `eventId`, `ticketTypeId` | Long | the path |
| `ticketTypeName`, `price` | String, BigDecimal | copied from the ticket type when the ticket is issued |
| `buyerEmail` | String | the request body |
| `issuedAt` | Instant | set by the server |
| `idempotencyKey` | UUID | the `Idempotency-Key` header; stored, never returned |

**Request body:** `{"buyerEmail": "ama@example.com"}`. Required, a valid email address, at most 254
characters. One request is one ticket: a buyer who wants two sends two requests, each with its own
key.

**Response body:** every field above except `idempotencyKey`.

The name and price are copied because a ticket type can be edited at any time
(`TicketTypeService.update` replaces the whole object); without the copy, the history would show
today's price rather than the price paid.

## 3. Endpoints

| Verb | URI | Purpose |
| --- | --- | --- |
| POST | `/api/events/{eventId}/ticket-types/{ticketTypeId}/tickets` | claim a ticket |
| GET | `/api/events/{eventId}/ticket-types/{ticketTypeId}/tickets/{ticketId}` | read one ticket |

The POST needs the header `Idempotency-Key`, a UUID the client makes once per purchase and sends
again on every retry. The GET exists so that the `Location` of a 201 points at something a client
can fetch.

## 4. Status codes

| Outcome | Code |
| --- | --- |
| First request: ticket issued | 201, the ticket, `Location` |
| Retry: same key, same request | 200, the same ticket, the same `Location` |
| Ticket type sold out | 409 |
| Unknown event or ticket type, or a ticket type of another event | 404 |
| Invalid body | 400, with field-level detail |
| `Idempotency-Key` missing or not a UUID | 400, with field-level detail |
| Same key, different request | 422 |

Every error uses the starter's existing error body, `ApiError` (timestamp, status, error,
message, fields). No second error format is added.

## 5. Decisions

**D1. A ticket belongs to a ticket type.** Capacity lives on the ticket type, and every ticket type
already belongs to one event, so the event stays in the path. "Sold out" then means one ticket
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

The ticket service checks in this order:

1. The key is present and a UUID, and the body is valid. If not: 400.
2. Look up the key.
   - Found, same request: if the event and ticket type still exist, 200 with the stored ticket;
     if either has been deleted, 404. Nothing is saved.
   - Found, different request (another ticket type or another email): 422. Nothing is saved.
   - Not found: go on.
3. The event and ticket type exist, and the ticket type belongs to the event. If not: 404.
4. The ticket type has a place left. If not: 409. Nothing is saved.
5. Save the ticket with its key and the copied name and price: 201.

```mermaid
flowchart TD
    A["POST ticket"] --> B(["Key and body valid?"])
    B -->|no| R400["400"]
    B -->|yes| K(["Key stored?"])
    K -->|"same request"| X(["Event and type still exist?"])
    X -->|yes| R200["200, the stored ticket"]
    X -->|no| R404a["404"]
    K -->|"different request"| R422["422"]
    K -->|no| E(["Event and type exist?"])
    E -->|no| R404b["404"]
    E -->|yes| S(["Place left?"])
    S -->|no| R409["409, nothing saved"]
    S -->|yes| R201["Save ticket and key: 201"]
```

| After | First request | Second request, same key and body |
| --- | --- | --- |
| Tickets stored | 1 | still 1 |
| Places used | 1 | still 1 |
| Response | 201, the ticket, `Location` | 200, the same ticket, the same `Location` |

The key is checked before the sold-out check, so the buyer whose ticket took the last place still
gets it on retry instead of "sold out". A retry of a refused request finds no key, because nothing
was saved, and is checked again as a new request. Deleting keys when an event is deleted was
considered and rejected: it would change `EventService.delete` and destroy history. Cost: after a
delete, a retry gets 404 instead of the ticket.

**D6. Two requests at the same moment: atomic map operations.** Checking and saving in two separate
steps lets a second request slip in between: two buyers both see one place left, or a retry
arrives while the first request is still running. Both steps therefore happen as one indivisible
step. Tickets are stored in a map by key and created inside `compute` for that key, so a retry
waits, then finds the ticket (200). Inside it, the ticket type's sold count is raised only if a
place is left, again with `compute`; otherwise the step fails and nothing changes (409).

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

Rejected: a hand-written lock (locks are the last resort); a lock per ticket type (the same key on
two ticket types would slip through); an atomic counter alone (it stops overselling but not
duplicates); a single worker queue (it serialises every request, like one lock); pre-made seats
(capacity can change at any time through the existing PUT); a database (the starter has none).
Costs: the map still locks one entry internally while the step runs; it works only while the API
runs as one copy with data in memory; proving it needs a test that fires many requests at once.

## 6. What stays exactly as it is

The feature lives in new classes. The global handler gets entries for the feature's own new
exceptions only. The key is read as text and checked by the ticket service, so the errors the
existing endpoints return today (for example for `/api/events/abc`) do not change.

## 7. Known limits so far

- One running copy, data in memory: a restart empties issued tickets, as it already empties events.
- The API has no event cancellation, so a 404 after a delete cannot say why the event is gone.
