# Tomato Live

Spring Boot backend for high-throughput order dispatch and live rider tracking.

## Stack

- Java 21 / Spring Boot 3.4
- JPA + Flyway (H2 for local, Postgres for prod)
- Redis GEO + list queue when `REDIS_ENABLED=true` (in-memory GEO/queue otherwise)
- JWT auth (CUSTOMER, RESTAURANT, RIDER, ADMIN)
- SSE live tracking
- springdoc OpenAPI at `/docs`

## Quick start (local)

```bash
mvn spring-boot:run
```

Defaults: H2 in-memory, in-memory location store, `EVAL_MODE=true`, webhook secret `whsec_alopen_r2_test`.

## Production / Docker

```bash
docker compose up --build
```

Env (prod profile):

| Variable | Purpose |
|----------|---------|
| `DATABASE_URL` | JDBC URL |
| `DATABASE_USER` / `DATABASE_PASSWORD` | DB credentials |
| `REDIS_HOST` / `REDIS_PORT` | Redis |
| `REDIS_ENABLED=true` | Use Redis GEO + dispatch queue |
| `EVAL_MODE=true` | Enable `POST /api/eval/actors` |
| `PAYMENT_WEBHOOK_SECRET` | Must be `whsec_alopen_r2_test` for eval |
| `JWT_SECRET` | HMAC secret (≥32 bytes) |

## API contract

| Method | Path | Notes |
|--------|------|-------|
| POST | `/api/orders` | Header `Idempotency-Key` required |
| POST | `/api/orders/{id}/status` | Legal transitions only |
| GET | `/api/orders/{id}` | Order JSON (`id`, `status`, `total`, …) |
| GET | `/api/orders/{id}/track` | **SSE** stream, event name `tracking` |
| POST | `/api/riders/{id}/location` | ~5s pings |
| GET | `/api/riders/{id}/offers` | `{ "offers": [{ "offer_id", "order_id" }] }` |
| POST | `/api/riders/{id}/offers/{offerId}/accept` | Atomic assign |
| POST | `/api/payments/webhook` | `X-Signature: t=<unix>,v1=<hex>` |
| POST | `/api/eval/actors` | Eval harness (flag-gated) |
| POST | `/api/support/ask` | Grounded “where is my order?” / “why late?” |
| GET | `/docs` | OpenAPI UI |

### SSE tracking payload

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

### Payment signature

`v1 = hex(HMAC-SHA256(secret, "<t>.<raw body>"))`. Replays outside ±300s skew are rejected. Events are idempotent on `id`.

## Order state machine

`PLACED → ACCEPTED → READY → PICKED_UP → DELIVERED`, plus `CANCELLED` from `PLACED|ACCEPTED|READY`.

Restaurant may `ACCEPTED` only after payment webhook marks the order paid.

## Dispatch (walkthrough notes)

**How we prevent double assignment**

1. HTTP never assigns riders — `READY` only enqueues `orderId`.
2. Async `DispatchWorker` offers one rider at a time (30s timeout).
3. Accept uses `SELECT … FOR UPDATE` on the order and rider. Assignment succeeds only if `status=READY` and `rider_id IS NULL`, then increments rider `active_orders` under the same lock (capacity enforced).

**Accept after timeout**

Expired offers are marked `EXPIRED` and the order is re-queued to the next nearest rider. A late `accept` returns `409 OFFER_EXPIRED` / `ORDER_ALREADY_ASSIGNED`.

**Location write scale**

Each ping is an O(1) GEO upsert (Redis `GEOADD` + hash metadata, or concurrent map locally). Nearest-rider is `GEORADIUS` / haversine scan. Riders silent >60s are marked offline and removed from the GEO set.

## Simulator (G2)

```bash
python3 scripts/simulator.py
# TOMATO_BASE=http://localhost:8080
```

Creates 100 moving riders and 200 orders.

## Tests

```bash
mvn test
```

Includes concurrent accept race coverage and forged webhook rejection.
