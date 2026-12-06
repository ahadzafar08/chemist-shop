package com.chemistshop.purchases;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("purchase_lines")
public record PurchaseLine(
        @Id UUID id,
        @Column("purchase_id") UUID purchaseId,
        @Column("medicine_id") UUID medicineId,
        @Column("batch_number") String batchNumber,
        @Column("expiry_date") LocalDate expiryDate,
        @Column("pack_size") int packSize,
        int packs,
        @Column("units_received") int unitsReceived,
        @Column("purchase_price_per_unit") BigDecimal purchasePricePerUnit,
        @Column("mrp_per_unit") BigDecimal mrpPerUnit) {

    static PurchaseLine draft(PurchaseLineInput input, int unitsReceived) {
        return new PurchaseLine(null, null, input.medicineId(), input.batchNumber().trim(), input.expiryDate(),
                input.packSize(), input.packs(), unitsReceived,
                input.purchasePricePerUnit(), input.mrpPerUnit());
    }

    PurchaseLine forPurchase(UUID newPurchaseId) {
        return new PurchaseLine(id, newPurchaseId, medicineId, batchNumber, expiryDate,
                packSize, packs, unitsReceived, purchasePricePerUnit, mrpPerUnit);
    }
}
