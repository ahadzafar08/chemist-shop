ALTER TABLE bills
    DROP CONSTRAINT bills_status_check;

ALTER TABLE bills
    ADD CONSTRAINT bills_status_check CHECK (status IN ('DRAFT', 'CONFIRMED', 'CANCELLED')),
    ADD COLUMN cancelled_by VARCHAR(255),
    ADD COLUMN cancelled_at TIMESTAMPTZ,
    ADD COLUMN cancellation_reason VARCHAR(500);

ALTER TABLE bill_lines
    ADD COLUMN pack_quantity INTEGER NOT NULL DEFAULT 0 CHECK (pack_quantity >= 0),
    ADD COLUMN loose_quantity INTEGER NOT NULL DEFAULT 0 CHECK (loose_quantity >= 0),
    ADD COLUMN sale_units_recorded BOOLEAN NOT NULL DEFAULT FALSE;

UPDATE bill_lines SET loose_quantity = quantity;

ALTER TABLE bill_lines
    ADD CONSTRAINT bill_lines_sale_units_match
        CHECK (quantity::BIGINT = pack_quantity::BIGINT * pack_size + loose_quantity),
    ALTER COLUMN sale_units_recorded SET DEFAULT TRUE;

CREATE TABLE bill_returns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id VARCHAR(255) NOT NULL,
    bill_id UUID NOT NULL REFERENCES bills(id),
    idempotency_key UUID NOT NULL,
    reason VARCHAR(500) NOT NULL,
    returned_by VARCHAR(255) NOT NULL,
    returned_at TIMESTAMPTZ NOT NULL,
    total_refund NUMERIC(12, 2) NOT NULL CHECK (total_refund > 0),
    UNIQUE (shop_id, idempotency_key)
);

CREATE INDEX bill_returns_bill_idx ON bill_returns (bill_id, returned_at);

CREATE TABLE bill_return_lines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    return_id UUID NOT NULL REFERENCES bill_returns(id),
    bill_line_id UUID NOT NULL REFERENCES bill_lines(id),
    stock_batch_id UUID NOT NULL REFERENCES stock_batches(id),
    pack_quantity INTEGER NOT NULL CHECK (pack_quantity > 0),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    refund_amount NUMERIC(12, 2) NOT NULL CHECK (refund_amount > 0),
    UNIQUE (return_id, bill_line_id)
);

CREATE TABLE bill_refunds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id VARCHAR(255) NOT NULL,
    bill_id UUID NOT NULL REFERENCES bills(id),
    return_id UUID UNIQUE REFERENCES bill_returns(id),
    refund_type VARCHAR(20) NOT NULL CHECK (refund_type IN ('RETURN', 'CANCELLATION')),
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    payment_method VARCHAR(20) NOT NULL CHECK (payment_method IN ('CASH', 'UPI', 'CARD')),
    refunded_at TIMESTAMPTZ NOT NULL,
    recorded_by VARCHAR(255) NOT NULL,
    CHECK ((refund_type = 'RETURN' AND return_id IS NOT NULL)
        OR (refund_type = 'CANCELLATION' AND return_id IS NULL))
);

CREATE UNIQUE INDEX bill_refunds_cancellation_unique
    ON bill_refunds (bill_id)
    WHERE refund_type = 'CANCELLATION';
