package com.chemistshop.data;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ShopDataBackupServiceTest {

    private static final List<String> TABLE_NAMES = List.of(
            "medicines", "purchases", "purchase_lines", "stock_batches", "bills", "bill_lines",
            "payments", "shop_bill_sequences", "bill_returns", "bill_return_lines", "bill_refunds",
            "stock_adjustments");

    @Test
    void acceptsAValidEmptyBackupForTheAuthenticatedShop() {
        assertThatCode(() -> ShopDataBackupService.validateBackup("shop-a", emptyBackup("shop-a")))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsBackupFromAnotherShopAndInvalidCrossReferences() {
        assertThatThrownBy(() -> ShopDataBackupService.validateBackup("shop-a", emptyBackup("shop-b")))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("shop");

        BackupDocument backup = emptyBackup("shop-a");
        Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>(backup.tables());
        tables.put("purchase_lines", List.of(Map.of(
                "id", UUID.randomUUID().toString(),
                "purchase_id", UUID.randomUUID().toString(),
                "medicine_id", UUID.randomUUID().toString(),
                "batch_number", "LOT-1",
                "expiry_date", "2028-03-16",
                "pack_size", "10",
                "packs", "1",
                "units_received", "10",
                "purchase_price_per_unit", "2.50",
                "mrp_per_unit", "3.00")));

        assertThatThrownBy(() -> ShopDataBackupService.validateBackup(
                "shop-a", new BackupDocument(1, "shop-a", backup.createdAt(), tables)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("reference");
    }

    private static BackupDocument emptyBackup(String shopId) {
        Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();
        TABLE_NAMES.forEach(table -> tables.put(table, new ArrayList<>()));
        return new BackupDocument(1, shopId, Instant.parse("2026-03-16T00:00:00Z"), tables);
    }
}
