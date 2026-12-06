package com.chemistshop.medicines;

import jakarta.validation.constraints.Min;

public record MinimumStockInput(@Min(0) int minimumStockQuantity) {
}
