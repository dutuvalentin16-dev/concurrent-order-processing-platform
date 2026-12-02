# Local REST API

Base: `http://127.0.0.1:8080/api/v1`. JSON. Local synthetic testing only.

| Method | Path | Purpose |
|---|---|---|
| POST | `/orders` | Accept order; required `Idempotency-Key` header |
| GET | `/orders/{id}` | Current persisted order, no request key |
| GET | `/orders/{id}/events` | Ordered lifecycle audit events |
| GET | `/snapshot` | Coherent totals, inventory, recent orders/events, queue counts and controls |
| GET | `/actuator/health` (outside base) | Spring Boot health |
| GET | `/actuator/metrics` (outside base) | Available application metrics |

```bash
curl -i http://127.0.0.1:8080/api/v1/orders \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: example-order-001' \
  -d '{"sku":"DESK-01","quantity":2}'
```

First acceptance returns `202` with UUID, status `QUEUED`, and `replayed:false`. Matching replay returns `200`, current status and `replayed:true`. A changed valid payload with a previously used key returns `409`; unknown SKU or order returns `404`; validation failures return `400`. Keys are 1–100 ASCII letters/digits/dot/underscore/colon/hyphen, quantity 1–100. Valid SKUs: DESK-01, CHAIR-01, LAMP-01, MAT-01. No customer fields or payment details are accepted or stored. Client should reuse the same key on transient transport failures. No externally exposed API is included in GitHub Pages.
