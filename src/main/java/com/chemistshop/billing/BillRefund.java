package com.chemistshop.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("bill_refunds")
public record BillRefund(
        @Id UUID id,
        @Column("shop_id") String shopId,
        @Column("bill_id") UUID billId,
        @Column("return_id") UUID returnId,
        @Column("refund_type") BillRefundType refundType,
        BigDecimal amount,
        @Column("payment_method") PaymentMethod paymentMethod,
        @Column("refunded_at") Instant refundedAt,
        @Column("recorded_by") String recordedBy) {

    static BillRefund returned(BillReturn billReturn, String username, Instant now) {
        return new BillRefund(null, billReturn.shopId(), billReturn.billId(), billReturn.id(),
                BillRefundType.RETURN, billReturn.totalRefund(), PaymentMethod.CASH, now, username);
    }

    static BillRefund cancellation(Bill bill, Payment payment, String username, Instant now) {
        return new BillRefund(null, bill.shopId(), bill.id(), null, BillRefundType.CANCELLATION,
                payment.amount(), PaymentMethod.CASH, now, username);
    }
}
