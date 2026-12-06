package com.chemistshop.purchases;

import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("stock_adjustments")
public record StockAdjustment(
        @Id UUID id,
        @Column("shop_id") String shopId,
        @Column("stock_batch_id") UUID stockBatchId,
        @Column("previous_quantity") int previousQuantity,
        @Column("new_quantity") int newQuantity,
        String reason,
        @Column("adjusted_by") String adjustedBy,
        @Column("adjusted_at") Instant adjustedAt) {

    static StockAdjustment create(
            String shopId, UUID batchId, int previousQuantity, StockAdjustmentInput input,
            String username, Instant adjustedAt) {
        return new StockAdjustment(null, shopId, batchId, previousQuantity, input.newQuantity(),
                input.reason().trim(), username, adjustedAt);
    }
}
