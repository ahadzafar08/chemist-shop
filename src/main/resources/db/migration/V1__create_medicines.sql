CREATE TABLE medicines (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    shop_id VARCHAR(255) NOT NULL,
    brand_name VARCHAR(255) NOT NULL,
    composition VARCHAR(500) NOT NULL,
    strength VARCHAR(120) NOT NULL,
    dosage_form VARCHAR(120) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX medicines_shop_brand_idx ON medicines (shop_id, lower(brand_name));
CREATE INDEX medicines_shop_composition_idx ON medicines (shop_id, lower(composition));
