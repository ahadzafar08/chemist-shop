package com.chemistshop.billing;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

public record BillReturnLineInput(
        @NotNull UUID billLineId,
        @Min(1) int packQuantity) {
}
