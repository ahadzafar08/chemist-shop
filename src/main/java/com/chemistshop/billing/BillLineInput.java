package com.chemistshop.billing;

import java.util.UUID;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record BillLineInput(
        @NotNull UUID stockBatchId,
        @Min(0) int packQuantity,
        @Min(0) int looseQuantity) {

    public BillLineInput(UUID stockBatchId, int looseQuantity) {
        this(stockBatchId, 0, looseQuantity);
    }
}
