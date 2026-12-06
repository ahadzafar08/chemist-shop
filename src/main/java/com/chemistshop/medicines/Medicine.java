package com.chemistshop.medicines;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("medicines")
public record Medicine(
        @Id UUID id,
        @Column("shop_id") String shopId,
        @Column("brand_name") String brandName,
        String composition,
        String strength,
        @Column("dosage_form") String dosageForm,
        @Column("allow_loose_sale") boolean allowLooseSale,
        @Column("minimum_stock_quantity") int minimumStockQuantity,
        @Column("created_at") Instant createdAt,
        @Column("updated_at") Instant updatedAt) {

    Medicine updateFrom(MedicineInput input, Instant changedAt) {
        return new Medicine(id, shopId, input.brandName().trim(), input.composition().trim(),
                input.strength().trim(), input.dosageForm().trim(), input.allowLooseSale(), minimumStockQuantity,
                createdAt, changedAt);
    }

    Medicine withMinimumStockQuantity(int quantity, Instant changedAt) {
        return new Medicine(id, shopId, brandName, composition, strength, dosageForm, allowLooseSale, quantity,
                createdAt, changedAt);
    }

    static Medicine create(String shopId, MedicineInput input, Instant createdAt) {
        return new Medicine(null, shopId, input.brandName().trim(), input.composition().trim(),
                input.strength().trim(), input.dosageForm().trim(), input.allowLooseSale(), 0, createdAt, createdAt);
    }
}
