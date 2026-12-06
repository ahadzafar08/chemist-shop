package com.chemistshop.purchases;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("purchases")
public record Purchase(
        @Id UUID id,
        @Column("shop_id") String shopId,
        @Column("supplier_name") String supplierName,
        @Column("supplier_bill_number") String supplierBillNumber,
        @Column("supplier_bill_date") LocalDate supplierBillDate,
        PurchaseStatus status,
        @Column("created_by") String createdBy,
        @Column("created_at") Instant createdAt,
        @Column("confirmed_by") String confirmedBy,
        @Column("confirmed_at") Instant confirmedAt) {

    static Purchase draft(String shopId, PurchaseInput input, String createdBy, Instant now) {
        return new Purchase(null, shopId, input.supplierName().trim(), input.supplierBillNumber().trim(),
                input.supplierBillDate(), PurchaseStatus.DRAFT, createdBy, now, null, null);
    }

    Purchase confirmedBy(String username, Instant now) {
        return new Purchase(id, shopId, supplierName, supplierBillNumber, supplierBillDate,
                PurchaseStatus.CONFIRMED, createdBy, createdAt, username, now);
    }
}
