# Concurrent Order Processing Platform

A Java 21 backend engineering portfolio project: concurrent, idempotent order submission, a durable PostgreSQL work queue, atomic inventory reservation, retry/recovery and a browser operations console. All products and workload data are fictional. No real commerce, customers, payments or shipping.

## Quick start (local backend)

Requires Docker Engine and Compose v2. Run from the repository root:

```bash
export DB_PASSWORD="$(openssl rand -hex 24)"
docker compose up --build -d
bash scripts/api-smoke.sh
```

Open [local operations console](http://127.0.0.1:8080/?live=1) and submit a synthetic order in Orders. Keep the same idempotency key to retry. Use a new key to create a different order. Refresh to see the persisted outcome. No auth is implemented: **local educational use only**, port bound to loopback. Keep your demo database password for the lifetime of the Compose volume; `docker compose down -v` deletes the disposable database.

## Public dashboard

Explore the [live dashboard](https://dutuvalentin16-dev.github.io/concurrent-order-processing-platform/) on GitHub Pages, or open `docs/index.html` locally. The public demo is deliberately static and uses a reproducible parallel Java reference run: 1,161 requests, 870 unique orders, 291 duplicate replays, 700 fulfilled, 170 rejected. These are counts, **not a database throughput benchmark**. No live API or external service is contacted in public mode. The local Spring Boot console uses a separate PostgreSQL snapshot.

## Engineering design

- REST API, validation, Spring JDBC and transactional services; schema versioned by Flyway.
- Unique idempotency keys; a matching replay returns the same order ID, conflicting payload returns HTTP 409.
- Order + job + accepted event inserted in one transaction.
- Fixed-size parallel workers, `FOR UPDATE SKIP LOCKED`, a 30-second lease, token fencing and a bounded retry policy. Four maximum attempts.
- Atomic conditional stock update prevents overselling. Order status, inventory, job outcome and event commit together.
- PostgreSQL repeatable-read reporting snapshot, stock conservation, audit event history and Spring Actuator health/metrics.
- Java reference model with atomic CAS, separate from database implementation. See [architecture](ARCHITECTURE.md) and [API contract](API.md).

## Verification

```bash
bash scripts/verify-core.sh
python scripts/render-demo.py
# Real PostgreSQL required for Maven integration tests. Use a separate disposable test database:
DB_URL=jdbc:postgresql://localhost:5432/orders_test DB_USER=orders DB_PASSWORD="$DB_PASSWORD" mvn -B verify
python -m pip install playwright==1.57.0
python -m playwright install chromium
python checks/browser_smoke.py
```

**Local evidence:** Java reference checks, deterministic snapshot regeneration and Chromium desktop/mobile acceptance. **CI gates:** Maven/Spring Boot compilation, nine PostgreSQL integration tests plus HTTP contract test, Docker Compose live smoke, live browser acceptance, concurrent HTTP load check, then GitHub Pages. The [validated release workflow](https://github.com/dutuvalentin16-dev/concurrent-order-processing-platform/actions/runs/46904191458) completed these checks and published the static demo successfully. Tests mutate and clear the database, never point them at a database containing real data.

## Concurrent HTTP workload

With a disposable Compose stack running, `python scripts/load-test.py --orders 80 --threads 12` submits requests with deliberate duplicate keys, checks returned order IDs, waits for terminal states and verifies stock conservation. It prints observed latency percentiles for that local run, not a production benchmark. It consumes fictional inventory.

## Limits and trade-offs

One SKU per order; stock is reserved at fulfillment; no cancellation or stock replenishment. No distributed broker, external side effects, authentication or multi-tenant isolation. A dead-letter row is terminal and inspectable; automatic redrive is intentionally not exposed. The durable queue guarantees atomic database effects, not exactly-once delivery of external operations. No production SLA or performance claims. Use only synthetic data and never commit real payloads or credentials.
