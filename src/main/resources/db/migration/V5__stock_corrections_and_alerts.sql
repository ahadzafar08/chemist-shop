ALTER TABLE medicines
    ADD COLUMN minimum_stock_quantity INTEGER NOT NULL DEFAULT 0
        CHECK (minimum_stock_quantity >= 0);

CREATE TABLE stock_adjustments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id VARCHAR(255) NOT NULL,
    stock_batch_id UUID NOT NULL REFERENCES stock_batches(id),
    previous_quantity INTEGER NOT NULL CHECK (previous_quantity >= 0),
    new_quantity INTEGER NOT NULL CHECK (new_quantity >= 0),
    reason VARCHAR(500) NOT NULL CHECK (length(btrim(reason)) > 0),
    adjusted_by VARCHAR(255) NOT NULL,
    adjusted_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX stock_adjustments_shop_batch_time_idx
    ON stock_adjustments (shop_id, stock_batch_id, adjusted_at DESC);
