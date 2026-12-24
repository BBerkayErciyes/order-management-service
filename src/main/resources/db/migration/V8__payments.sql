ALTER TABLE orders DROP CONSTRAINT orders_status_check;
ALTER TABLE orders ADD CONSTRAINT orders_status_check
    CHECK (status IN ('NEW', 'PAID', 'APPROVED', 'SHIPPED', 'DELIVERED', 'CANCELLED', 'EXPIRED'));

ALTER TABLE orders ADD COLUMN payment_reference VARCHAR(100) UNIQUE;
ALTER TABLE orders ADD COLUMN payment_status VARCHAR(20)
    CHECK (payment_status IN ('PENDING', 'PAID', 'VOID', 'REFUND_DUE'));
ALTER TABLE orders ADD COLUMN payment_due_at TIMESTAMP(6) WITH TIME ZONE;

-- Open orders from before payments get a chance to pay. Older ones have no payment.
UPDATE orders
SET payment_reference = 'mock_' || gen_random_uuid(), payment_status = 'PENDING', payment_due_at = now() + interval '30 minutes'
WHERE status = 'NEW';

-- For the job that expires unpaid orders
CREATE INDEX idx_orders_unpaid_due ON orders (payment_due_at) WHERE status = 'NEW';

-- The provider's event id is the key, so an event can only be stored once.
CREATE TABLE payment_events (
    id          VARCHAR(100) PRIMARY KEY,
    order_id    BIGINT                      NOT NULL REFERENCES orders (id),
    type        VARCHAR(50)                 NOT NULL,
    received_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_payment_events_order_id ON payment_events (order_id);
