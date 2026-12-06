ALTER TABLE medicines
    ADD COLUMN allow_loose_sale BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE bills (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id VARCHAR(255) NOT NULL,
    bill_number VARCHAR(40),
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'CONFIRMED')),
    total NUMERIC(12, 2) NOT NULL CHECK (total >= 0),
    created_by VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    confirmed_by VARCHAR(255),
    confirmed_at TIMESTAMPTZ,
    payment_method VARCHAR(20) CHECK (payment_method IN ('CASH', 'UPI', 'CARD'))
);

CREATE UNIQUE INDEX bills_shop_number_unique
    ON bills (shop_id, bill_number)
    WHERE bill_number IS NOT NULL;
CREATE INDEX bills_shop_created_idx ON bills (shop_id, created_at DESC);

CREATE TABLE bill_lines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    bill_id UUID NOT NULL REFERENCES bills(id),
    medicine_id UUID NOT NULL REFERENCES medicines(id),
    stock_batch_id UUID NOT NULL REFERENCES stock_batches(id),
    medicine_name VARCHAR(255) NOT NULL,
    batch_number VARCHAR(100) NOT NULL,
    pack_size INTEGER NOT NULL CHECK (pack_size > 0),
    quantity INTEGER NOT NULL CHECK (quantity > 0),
    unit_price NUMERIC(12, 2) NOT NULL CHECK (unit_price > 0),
    line_total NUMERIC(12, 2) NOT NULL CHECK (line_total > 0)
);

CREATE INDEX bill_lines_bill_idx ON bill_lines (bill_id, id);

CREATE TABLE payments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    bill_id UUID NOT NULL UNIQUE REFERENCES bills(id),
    amount NUMERIC(12, 2) NOT NULL CHECK (amount > 0),
    payment_method VARCHAR(20) NOT NULL CHECK (payment_method IN ('CASH', 'UPI', 'CARD')),
    paid_at TIMESTAMPTZ NOT NULL,
    recorded_by VARCHAR(255) NOT NULL
);

CREATE TABLE shop_bill_sequences (
    shop_id VARCHAR(255) PRIMARY KEY,
    next_number BIGINT NOT NULL CHECK (next_number > 0)
);
