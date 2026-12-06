package com.chemistshop.purchases;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StockAdjustmentInput(
        @Min(0) int newQuantity,
        @NotBlank @Size(max = 500) String reason) {
}
