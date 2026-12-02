#!/usr/bin/env bash
set -euo pipefail
base=${BASE_URL:-http://127.0.0.1:8080}
for i in $(seq 1 60); do if curl -fsS "$base/actuator/health" >/dev/null; then break; fi; sleep 2; done
curl -fsS "$base/actuator/health"
key="smoke-$(date +%s)-${RANDOM}"
body='{"sku":"MAT-01","quantity":1}'
first=$(curl -fsS -H 'Content-Type: application/json' -H "Idempotency-Key: $key" -d "$body" "$base/api/v1/orders")
second=$(curl -fsS -H 'Content-Type: application/json' -H "Idempotency-Key: $key" -d "$body" "$base/api/v1/orders")
order_id=$(python3 - "$first" "$second" <<'PY'
import json,sys
a,b=map(json.loads,sys.argv[1:]);assert a['id']==b['id'] and not a['replayed'] and b['replayed'];print(a['id'])
PY
)
for i in $(seq 1 40); do
  state=$(curl -fsS "$base/api/v1/orders/$order_id" | python3 -c 'import json,sys; print(json.load(sys.stdin)["status"])')
  if [[ "$state" == FULFILLED ]]; then break; fi
  sleep 1
done
[[ "$state" == FULFILLED ]]
curl -fsS "$base/api/v1/snapshot" | python3 -c 'import json,sys; d=json.load(sys.stdin); assert d["mode"]=="local PostgreSQL" and all(r["consumed"]==r["fulfilled"] for r in d["controls"])'
echo 'Live API smoke passed'
