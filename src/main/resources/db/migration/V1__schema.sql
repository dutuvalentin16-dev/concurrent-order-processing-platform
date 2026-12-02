CREATE TABLE inventory (
 sku varchar(30) PRIMARY KEY, label varchar(80) NOT NULL,
 initial_stock integer NOT NULL CHECK (initial_stock >= 0),
 available integer NOT NULL CHECK (available BETWEEN 0 AND initial_stock),
 price_cents integer NOT NULL CHECK (price_cents > 0)
);
INSERT INTO inventory VALUES ('DESK-01','Standing desk',240,240,24900),('CHAIR-01','Office chair',320,320,15900),('LAMP-01','Task lamp',480,480,4900),('MAT-01','Desk mat',560,560,2900);
CREATE TABLE orders (
 id uuid PRIMARY KEY, request_key varchar(100) NOT NULL UNIQUE,
 sku varchar(30) NOT NULL REFERENCES inventory(sku), quantity integer NOT NULL CHECK(quantity BETWEEN 1 AND 100),
 unit_cents integer NOT NULL CHECK(unit_cents > 0),
 status varchar(20) NOT NULL CHECK(status IN ('QUEUED','FULFILLED','REJECTED','DEAD_LETTER')),
 created_at timestamptz NOT NULL DEFAULT clock_timestamp(), completed_at timestamptz,
 CHECK ((status = 'QUEUED') = (completed_at IS NULL))
);
CREATE TABLE jobs (
 order_id uuid PRIMARY KEY REFERENCES orders(id),
 state varchar(20) NOT NULL CHECK(state IN ('READY','RUNNING','DONE','DEAD')),
 attempts integer NOT NULL DEFAULT 0 CHECK(attempts BETWEEN 0 AND 4),
 available_at timestamptz NOT NULL DEFAULT clock_timestamp(),
 lease_until timestamptz, token uuid,
 CHECK ((state = 'RUNNING') = (token IS NOT NULL AND lease_until IS NOT NULL)),
 CHECK (state = 'RUNNING' OR (token IS NULL AND lease_until IS NULL))
);
CREATE INDEX jobs_ready_idx ON jobs(available_at,order_id) WHERE state='READY';
CREATE INDEX jobs_lease_idx ON jobs(lease_until,order_id) WHERE state='RUNNING';
CREATE TABLE order_events (
 id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 order_id uuid NOT NULL REFERENCES orders(id), kind varchar(40) NOT NULL,
 attempt integer NOT NULL DEFAULT 0, occurred_at timestamptz NOT NULL DEFAULT clock_timestamp()
);
CREATE INDEX events_order_idx ON order_events(order_id,id);
CREATE INDEX orders_created_idx ON orders(created_at DESC,id);
