# Tomato Live

Spring Boot backend + web UI for high-throughput **order dispatch** and **live rider tracking**.

Stack: Java 21 · Spring Boot 3.4 · JWT authz · JPA/Flyway · Redis GEO (optional) · **Kafka domain events** · SSE tracking · springdoc OpenAPI.

---

## Quick start

```bash
mvn spring-boot:run
# UI:   http://localhost:8080/
# Docs: http://localhost:8080/docs
```

Local defaults: H2, in-memory location store, Kafka **off** (events logged), demo users seeded.

### Demo login (UI)

| Username | Password | Role |
|----------|----------|------|
| `admin` | `tomato123` | ADMIN |
| `customer1` | `tomato123` | CUSTOMER |
| `restaurant1` | `tomato123` | RESTAURANT |
| `rider1` | `tomato123` | RIDER |

### Full stack (Postgres + Redis + Kafka)

```bash
docker compose up --build
```

| Variable | Default / notes |
|----------|-----------------|
| `EVAL_MODE` | `true` in compose — enables `/api/eval/**` |
| `DEMO_SEED` | `true` — seeds demo users |
| `KAFKA_ENABLED` | `true` in prod profile / compose |
| `KAFKA_BOOTSTRAP_SERVERS` | `kafka:9092` in compose |
| `REDIS_ENABLED` | `true` in compose |
| `PAYMENT_WEBHOOK_SECRET` | `whsec_alopen_r2_test` |
| `JWT_SECRET` | HMAC secret (≥32 bytes) |

---

## Architecture

```
Browser UI ──JWT──► REST API ──► Services ──► Postgres
                         │              │
                         │              ├── Redis GEO (rider locations)
                         │              └── Dispatch worker (offers)
                         │
                         └── EventPublisher ──► Kafka topics
                                    │
                                    └── DispatchReadyListener ──► dispatch queue
```

- **HTTP never assigns riders.** `READY` publishes `order.ready` (and enqueues locally if Kafka is off).
- **Kafka** carries domain events; the `tomato.dispatch.ready` consumer feeds the async dispatch worker.
- **SSE** (`GET /api/orders/{id}/track`) pushes live status / rider lat-lng / ETA to customers.

### Kafka topics

| Topic | Events |
|-------|--------|
| `tomato.order.events` | `order.created`, `order.status_changed`, `order.ready` |
| `tomato.dispatch.ready` | `order.ready` → consumed → enqueue dispatch |
| `tomato.rider.events` | `rider.location_updated` |
| `tomato.payment.events` | `payment.succeeded` |

Event envelope:

```json
{
  "eventId": "uuid",
  "type": "order.ready",
  "aggregateId": "order-id",
  "occurredAt": "2026-12-23T00:00:00Z",
  "payload": { "status": "READY" }
}
```

---

## Authentication & authorization

### Roles

`CUSTOMER` · `RESTAURANT` · `RIDER` · `ADMIN`

JWT claim `role` + Spring Security `ROLE_*`. Stateless API (Bearer token).

### Who can do what

| Action | CUSTOMER | RESTAURANT | RIDER | ADMIN |
|--------|----------|------------|-------|-------|
| Create order | ✓ | | | ✓ |
| Accept / mark READY | | ✓ (own) | | ✓ |
| Pick up / deliver | | | ✓ (assigned) | ✓ |
| Cancel (before pickup) | ✓ (own) | ✓ (own) | | ✓ |
| Location ping / accept offer | | | ✓ (self) | ✓ |
| Support ask | ✓ (visible orders) | ✓ | ✓ | ✓ |

Illegal transitions and wrong-role actions return the shared error shape (below).

### Consistent error format

```json
{
  "timestamp": "2026-12-23T09:00:00Z",
  "status": 409,
  "code": "ILLEGAL_TRANSITION",
  "message": "Illegal transition from PLACED to READY",
  "details": []
}
```

---

## Order state machine

```
PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED
   │         │        │
   └─────────┴────────┴──► CANCELLED
```

- Restaurant may **ACCEPTED** only after payment webhook marks `paid=true`.
- **READY** triggers async dispatch (Kafka and/or in-process queue).
- Cancel not allowed after `PICKED_UP`.

---

## API reference

Base URL: `http://localhost:8080`  
Auth header (unless noted): `Authorization: Bearer <jwt>`  
OpenAPI UI: [`/docs`](http://localhost:8080/docs)

---

### `POST /api/auth/login`

**Auth:** none  

**Body:**
```json
{ "username": "customer1", "password": "tomato123" }
```
`username` may be display name **or** actor UUID.

**200:**
```json
{
  "token": "<jwt>",
  "id": "...",
  "displayName": "customer1",
  "role": "CUSTOMER",
  "capacity": null
}
```

**401** `UNAUTHORIZED` — bad credentials.

---

### `GET /api/auth/me`

**Auth:** any role  

**200:** `{ "id", "displayName", "role", "capacity", "online" }`

---

### `GET /api/restaurants`

**Auth:** any authenticated user  

**200:** `[ { "id", "displayName" }, ... ]` — restaurants available for ordering.

---

### `POST /api/orders`

**Auth:** CUSTOMER or ADMIN  
**Header (required):** `Idempotency-Key: <opaque string>`

**Body:**
```json
{
  "restaurantId": "<uuid>",
  "total": 249.00,
  "restaurantLat": 12.9716,
  "restaurantLng": 77.5946,
  "deliveryLat": 12.9750,
  "deliveryLng": 77.5990
}
```

**200:** order JSON (`id`, `status`=`PLACED`, `total`, `paid`=`false`, …).  
Same key + customer → same order (idempotent).  

**Side effects:** Kafka/log `order.created`.

---

### `GET /api/orders/{id}`

**Auth:** customer / restaurant / assigned rider / admin of that order  

**200:** full order JSON including `paid`, `riderId`, `etaSeconds`.

---

### `POST /api/orders/{id}/status`

**Auth:** role-gated (see table)  

**Body:**
```json
{ "status": "ACCEPTED", "reason": "optional for CANCELLED" }
```

**200:** updated order.  
**409** `PAYMENT_REQUIRED` if accepting unpaid order.  
**409** `ILLEGAL_TRANSITION` if state machine rejects.  

**Side effects:**  
- status event on `tomato.order.events`  
- if `READY` → `tomato.dispatch.ready` (+ local enqueue when Kafka off)

---

### `GET /api/orders/{id}/track`

**Auth:** same visibility as get order  
**Produces:** `text/event-stream` (SSE)

Events named `tracking` with JSON data:

```json
{
  "orderId": "...",
  "status": "PICKED_UP",
  "riderId": "...",
  "riderLat": 12.97,
  "riderLng": 77.59,
  "etaSeconds": 420
}
```

UI uses authenticated `fetch` streaming (browsers cannot set `Authorization` on `EventSource`).

---

### `POST /api/riders/{id}/location`

**Auth:** that rider or ADMIN  

**Body:** `{ "lat": 12.97, "lng": 77.59 }`  

**200:** `{ "status": "ok" }`  

Stores point in Redis GEO or in-memory store; marks rider online; refreshes ETA on active orders; emits `rider.location_updated`.  
Riders silent **> 60s** are treated offline by dispatch.

---

### `GET /api/riders/{id}/offers`

**Auth:** that rider or ADMIN  

**200:**
```json
{ "offers": [ { "offer_id": "...", "order_id": "..." } ] }
```
Only **PENDING** and unexpired (30s) offers.

---

### `POST /api/riders/{id}/offers/{offerId}/accept`

**Auth:** that rider or ADMIN  

**200:** assigned order JSON.  

**Concurrency:** `SELECT … FOR UPDATE` on order + rider. Succeeds only if `status=READY` and `rider_id IS NULL` and capacity remains.  

**409** examples: `OFFER_EXPIRED`, `ORDER_ALREADY_ASSIGNED`, `RIDER_AT_CAPACITY`, `RIDER_OFFLINE`.

Late accept after timeout → offer expired / order already with next rider.

---

### `POST /api/payments/webhook`

**Auth:** none (signature instead)  
**Header:** `X-Signature: t=<unix seconds>,v1=<hex>`  

`v1 = hex(HMAC-SHA256(secret, "<t>.<raw body>"))`  
Secret default: `whsec_alopen_r2_test`  
Skew window: ±300s (replay protection).  

**Body:**
```json
{
  "id": "evt_123",
  "type": "payment.succeeded",
  "data": { "order_id": "...", "amount": 249.00 }
}
```

**200:** `{ "status": "ok" }`  
Idempotent on event `id`. Marks order `paid=true`. Emits `payment.succeeded`.  
**401** forged / skewed signatures.

---

### `POST /api/support/ask`

**Auth:** user with visibility on the order  

**Body:**
```json
{ "question": "where is my order?", "orderId": "..." }
```

**200:**
```json
{ "answer": "... grounded in real status/location ...", "delayReason": "DISPATCH_NO_RIDER" }
```

Never invents status — reads DB + location store only. Handles “where is my order?” and “why is it late?” / delay classification for ops.

---

### `POST /api/eval/actors`

**Auth:** none when `EVAL_MODE=true` (disabled otherwise → 404)  

**Body:**
```json
{
  "riders": 10,
  "restaurants": 2,
  "customers": 5,
  "near": { "lat": 12.97, "lng": 77.59 },
  "rider_capacity": 2
}
```

**200:**
```json
{
  "riders": [ { "id", "token", "capacity" } ],
  "restaurants": [ { "id", "token" } ],
  "customers": [ { "id", "token" } ]
}
```

Used by automated eval harness / simulator.

---

### Ops / docs

| Method | Path | Notes |
|--------|------|-------|
| GET | `/` | Web UI |
| GET | `/docs` | Swagger UI |
| GET | `/v3/api-docs` | OpenAPI JSON |
| GET | `/actuator/health` | Liveness |

---

## Web UI

Served from Spring static resources (`src/main/resources/static`).

- Login → JWT in `localStorage`
- Role panels: customer (order + pay + track + support), restaurant/rider (status), rider (pings + offers)
- Mock payment signs webhooks in-browser with the **demo** secret (local/eval only)

---

## Dispatch walkthrough (eval talking points)

**Double assignment prevention**  
Accept path locks the order row; assignment requires `READY` + null `rider_id`. Capacity incremented under rider lock.

**Accept after timeout**  
Expired offers marked `EXPIRED`; order re-queued to next nearest rider. Late accept → `409`.

**Location scale**  
O(1) GEO upsert per ping; nearest query via Redis `GEORADIUS` or haversine over in-memory map.

**Kafka vs HTTP**  
READY only publishes/enqueues; offer creation runs in `DispatchWorker`, not the request thread.

---

## Tests & simulator

```bash
mvn test
python3 scripts/simulator.py   # 100 riders, 200 orders (needs running app)
```

---

## Project layout

```
src/main/java/com/tomato/live/
  api/           REST controllers + DTOs + errors
  config/        properties, Kafka topics, demo seeder
  domain/        entities + state machine
  events/        EventPublisher, Kafka publisher/listener
  security/      JWT filter + SecurityConfig
  service/       order, rider, dispatch, payment, support, auth
  worker/        DispatchWorker
src/main/resources/static/   Web UI
```
