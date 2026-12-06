package com.chemistshop.purchases;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public record InventoryAlerts(
        int nearExpiryDays,
        List<LowStock> lowStock,
        List<Expiry> expired,
        List<Expiry> nearExpiry) {

    public record LowStock(UUID medicineId, String medicineName, long availableQuantity, int minimumQuantity) {
    }

    public record Expiry(
            UUID batchId,
            UUID medicineId,
            String medicineName,
            String batchNumber,
            LocalDate expiryDate,
            int quantityOnHand) {
    }
}
