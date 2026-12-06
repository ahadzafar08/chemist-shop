package com.chemistshop.purchases;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record PurchaseLineInput(
        @NotNull UUID medicineId,
        @NotBlank @Size(max = 100) String batchNumber,
        @NotNull LocalDate expiryDate,
        @Min(1) int packSize,
        @Min(1) int packs,
        @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 10, fraction = 2)
                BigDecimal purchasePricePerUnit,
        @NotNull @DecimalMin(value = "0.00", inclusive = false) @Digits(integer = 10, fraction = 2)
                BigDecimal mrpPerUnit) {
}
