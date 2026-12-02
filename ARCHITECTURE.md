# Architecture and correctness

```mermaid
flowchart LR
  C[Local REST client] --> API[Spring Boot controller]
  API --> S[Transactional order service]
  S --> PG[(PostgreSQL: orders + jobs + inventory + events)]
  W[Bounded scheduled worker pool] --> S
  PG --> R[Repeatable-read snapshot]
  R --> UI[Local operations console]
  M[Separate Java CAS reference engine] --> F[Canonical aggregate fixture]
  F --> P[Static public dashboard]
```

## Transaction boundaries

1. `submit`: validate key and SKU; insert with unique request key, create one ready job and append accepted event. A concurrent duplicate waits on the uniqueness conflict; a subsequent READ COMMITTED statement sees the winning row. A replay returns its current status, not a byte-identical original response. Keys are global to this local demo.
2. `claim`: select one eligible row using row lock + SKIP LOCKED; increment attempts, set a unique token and database-clock lease. Committed independently before processing. A crashed worker's job becomes eligible after the lease. Expired last attempt transitions to DEAD.
3. `process`: lock job and verify token and unexpired lease; conditional stock decrement; terminal status, job and event committed atomically. The lock prevents a reclaimer from taking over while the transaction runs. Business shortage is terminal REJECTED, not a transient failure.
4. `fail`: separate transaction verifies token; schedules 1, 2, 4 second retry or moves to DEAD. If the lease has expired the next claimant recovers it. No external I/O is performed inside a transaction.

## Invariants

- `0 <= available <= initial_stock`; consumed equals sum of fulfilled quantities for each SKU.
- Exactly one job per accepted order; request key unique. An inventory mutation and its terminal status cannot commit separately.
- Stale worker tokens cannot process or reschedule a job. Lease is checked before row lock is held for processing.
- Snapshot queries share a repeatable-read transaction so cross-table totals are coherent. Recent events/orders are limited to 100; totals cover all orders.

## Failure scenarios

| Scenario | Expected handling |
|---|---|
| Repeated identical submit | Same order ID, one job |
| Same key, changed known SKU or quantity | Conflict |
| Oversubscribed inventory | Atomic rejection without negative stock |
| Worker dies after claim | Expired lease reclaimed; new token |
| Worker dies during transaction | Rollback; lease recovery |
| Retry budget exhausted | Dead-letter status |
| Lost response after commit | Idempotent submit replays current status |

## Scope

Use local, fictional input. PostgreSQL queue chosen over Kafka to preserve one database transaction boundary; no claim of external exactly-once effects. Reference model uses atomic compare-and-set per SKU and concurrent map per request key. It is not the database implementation. Its reproducible aggregate output contains no request IDs, timings or database metrics. Integration tests exercise actual PostgreSQL separately. No production auth, load benchmark, multi-item reservations, inventory replenishment or dead-letter replay API.
