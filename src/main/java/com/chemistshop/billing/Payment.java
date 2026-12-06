package com.chemistshop.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("payments")
public record Payment(
        @Id UUID id,
        @Column("bill_id") UUID billId,
        BigDecimal amount,
        @Column("payment_method") PaymentMethod paymentMethod,
        @Column("paid_at") Instant paidAt,
        @Column("recorded_by") String recordedBy) {

    static Payment received(Bill bill, String username, PaymentMethod method, Instant now) {
        return new Payment(null, bill.id(), bill.total(), method, now, username);
    }
}
