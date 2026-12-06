package com.chemistshop.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("bill_returns")
public record BillReturn(
        @Id UUID id,
        @Column("shop_id") String shopId,
        @Column("bill_id") UUID billId,
        @Column("idempotency_key") UUID idempotencyKey,
        String reason,
        @Column("returned_by") String returnedBy,
        @Column("returned_at") Instant returnedAt,
        @Column("total_refund") BigDecimal totalRefund) {

    static BillReturn recorded(
            String shopId,
            UUID billId,
            UUID idempotencyKey,
            String reason,
            String username,
            Instant now,
            BigDecimal amount) {
        return new BillReturn(null, shopId, billId, idempotencyKey, reason, username, now, amount);
    }
}
