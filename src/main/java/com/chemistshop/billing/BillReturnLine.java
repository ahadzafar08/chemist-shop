package com.chemistshop.billing;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("bill_return_lines")
public record BillReturnLine(
        @Id UUID id,
        @Column("return_id") UUID returnId,
        @Column("bill_line_id") UUID billLineId,
        @Column("stock_batch_id") UUID stockBatchId,
        @Column("pack_quantity") int packQuantity,
        int quantity,
        @Column("refund_amount") BigDecimal refundAmount) {

    static BillReturnLine recorded(BillReturn billReturn, BillLine soldLine, int packs, int units,
            BigDecimal amount) {
        return new BillReturnLine(null, billReturn.id(), soldLine.id(), soldLine.stockBatchId(),
                packs, units, amount);
    }
}
