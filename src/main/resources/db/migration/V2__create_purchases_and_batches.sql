CREATE TABLE purchases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id VARCHAR(255) NOT NULL,
    supplier_name VARCHAR(255) NOT NULL,
    supplier_bill_number VARCHAR(120) NOT NULL,
    supplier_bill_date DATE NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'CONFIRMED')),
    created_by VARCHAR(255) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    confirmed_by VARCHAR(255),
    confirmed_at TIMESTAMPTZ
);

CREATE UNIQUE INDEX purchases_supplier_bill_unique
    ON purchases (shop_id, lower(btrim(supplier_name)), lower(btrim(supplier_bill_number)));
CREATE INDEX purchases_shop_created_idx ON purchases (shop_id, created_at DESC);

CREATE TABLE purchase_lines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    purchase_id UUID NOT NULL REFERENCES purchases(id),
    medicine_id UUID NOT NULL REFERENCES medicines(id),
    batch_number VARCHAR(100) NOT NULL,
    expiry_date DATE NOT NULL,
    pack_size INTEGER NOT NULL CHECK (pack_size > 0),
    packs INTEGER NOT NULL CHECK (packs > 0),
    units_received INTEGER NOT NULL CHECK (units_received > 0),
    purchase_price_per_unit NUMERIC(12, 2) NOT NULL CHECK (purchase_price_per_unit > 0),
    mrp_per_unit NUMERIC(12, 2) NOT NULL CHECK (mrp_per_unit > 0)
);

CREATE INDEX purchase_lines_purchase_idx ON purchase_lines (purchase_id);

CREATE TABLE stock_batches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id VARCHAR(255) NOT NULL,
    medicine_id UUID NOT NULL REFERENCES medicines(id),
    purchase_line_id UUID NOT NULL UNIQUE REFERENCES purchase_lines(id),
    batch_number VARCHAR(100) NOT NULL,
    expiry_date DATE NOT NULL,
    pack_size INTEGER NOT NULL CHECK (pack_size > 0),
    packs_received INTEGER NOT NULL CHECK (packs_received > 0),
    initial_quantity INTEGER NOT NULL CHECK (initial_quantity > 0),
    quantity_on_hand INTEGER NOT NULL CHECK (quantity_on_hand >= 0),
    purchase_price_per_unit NUMERIC(12, 2) NOT NULL CHECK (purchase_price_per_unit > 0),
    mrp_per_unit NUMERIC(12, 2) NOT NULL CHECK (mrp_per_unit > 0),
    received_at TIMESTAMPTZ NOT NULL,
    received_by VARCHAR(255) NOT NULL
);

CREATE INDEX stock_batches_shop_expiry_idx ON stock_batches (shop_id, expiry_date, id);
