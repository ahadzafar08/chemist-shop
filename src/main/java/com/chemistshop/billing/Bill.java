package com.chemistshop.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("bills")
public record Bill(
        @Id UUID id,
        @Column("shop_id") String shopId,
        @Column("bill_number") String billNumber,
        BillStatus status,
        BigDecimal total,
        @Column("created_by") String createdBy,
        @Column("created_at") Instant createdAt,
        @Column("confirmed_by") String confirmedBy,
        @Column("confirmed_at") Instant confirmedAt,
        @Column("payment_method") PaymentMethod paymentMethod,
        @Column("cancelled_by") String cancelledBy,
        @Column("cancelled_at") Instant cancelledAt,
        @Column("cancellation_reason") String cancellationReason) {

    static Bill draft(String shopId, BigDecimal total, String username, Instant now) {
        return new Bill(null, shopId, null, BillStatus.DRAFT, total, username, now, null, null, null,
                null, null, null);
    }

    Bill confirmed(String number, String username, PaymentMethod method, Instant now) {
        return new Bill(id, shopId, number, BillStatus.CONFIRMED, total,
                createdBy, createdAt, username, now, method, null, null, null);
    }

    Bill cancelled(String username, String reason, Instant now) {
        return new Bill(id, shopId, billNumber, BillStatus.CANCELLED, total,
                createdBy, createdAt, confirmedBy, confirmedAt, paymentMethod, username, now, reason);
    }
}
