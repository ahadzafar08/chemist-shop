package com.chemistshop.billing;

import java.math.BigDecimal;
import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Column;
import org.springframework.data.relational.core.mapping.Table;

@Table("bill_lines")
public record BillLine(
        @Id UUID id,
        @Column("bill_id") UUID billId,
        @Column("medicine_id") UUID medicineId,
        @Column("stock_batch_id") UUID stockBatchId,
        @Column("medicine_name") String medicineName,
        @Column("batch_number") String batchNumber,
        @Column("pack_size") int packSize,
        int quantity,
        @Column("pack_quantity") int packQuantity,
        @Column("loose_quantity") int looseQuantity,
        @Column("sale_units_recorded") boolean saleUnitsRecorded,
        @Column("unit_price") BigDecimal unitPrice,
        @Column("line_total") BigDecimal lineTotal) {

    static BillLine from(BillLineInput input, String medicineName, String batchNumber, int packSize,
            BigDecimal unitPrice) {
        int quantity = input.packQuantity() * packSize + input.looseQuantity();
        return new BillLine(null, null, null, input.stockBatchId(), medicineName, batchNumber, packSize,
                quantity, input.packQuantity(), input.looseQuantity(), true, unitPrice,
                unitPrice.multiply(BigDecimal.valueOf(quantity)));
    }

    BillLine forBill(UUID newBillId, UUID newMedicineId) {
        return new BillLine(id, newBillId, newMedicineId, stockBatchId, medicineName,
                batchNumber, packSize, quantity, packQuantity, looseQuantity, saleUnitsRecorded, unitPrice,
                lineTotal);
    }
}
