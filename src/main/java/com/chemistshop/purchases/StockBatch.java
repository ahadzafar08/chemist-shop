package com.chemistshop.purchases;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("stock_batches")
public record StockBatch(
        @Id UUID id,
        @Column("shop_id") String shopId,
        @Column("medicine_id") UUID medicineId,
        @Column("purchase_line_id") UUID purchaseLineId,
        @Column("batch_number") String batchNumber,
        @Column("expiry_date") LocalDate expiryDate,
        @Column("pack_size") int packSize,
        @Column("packs_received") int packsReceived,
        @Column("initial_quantity") int initialQuantity,
        @Column("quantity_on_hand") int quantityOnHand,
        @Column("purchase_price_per_unit") BigDecimal purchasePricePerUnit,
        @Column("mrp_per_unit") BigDecimal mrpPerUnit,
        @Column("received_at") Instant receivedAt,
        @Column("received_by") String receivedBy) {

    static StockBatch received(Purchase purchase, PurchaseLine line, String username, Instant now) {
        return new StockBatch(null, purchase.shopId(), line.medicineId(), line.id(), line.batchNumber(),
                line.expiryDate(), line.packSize(), line.packs(), line.unitsReceived(), line.unitsReceived(),
                line.purchasePricePerUnit(), line.mrpPerUnit(), now, username);
    }

    public StockBatch withQuantityOnHand(int quantity) {
        return new StockBatch(id, shopId, medicineId, purchaseLineId, batchNumber, expiryDate, packSize,
                packsReceived, initialQuantity, quantity, purchasePricePerUnit, mrpPerUnit, receivedAt, receivedBy);
    }
}
