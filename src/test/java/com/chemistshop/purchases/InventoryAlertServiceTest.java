package com.chemistshop.purchases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.chemistshop.medicines.Medicine;
import com.chemistshop.medicines.MedicineRepository;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;

class InventoryAlertServiceTest {

    private final MedicineRepository medicineRepository = mock(MedicineRepository.class);
    private final StockBatchRepository batchRepository = mock(StockBatchRepository.class);
    private final InventoryAlertService service =
            new InventoryAlertService(medicineRepository, batchRepository, 90);

    @Test
    void alertsExcludeExpiredStockAndHonorMinimumAndNearExpiryThresholds() {
        LocalDate today = LocalDate.now();
        Medicine lowStock = medicine("Sample A", 20);
        Medicine atMinimum = medicine("Sample B", 5);
        Medicine withoutStock = medicine("Sample C", 1);
        when(medicineRepository.search("shop-17", ""))
                .thenReturn(Flux.just(lowStock, atMinimum, withoutStock));
        when(batchRepository.findAllByShopId("shop-17")).thenReturn(Flux.just(
                batch(lowStock, "EXPIRED", today.minusDays(1), 50),
                batch(lowStock, "NEAR", today.plusDays(90), 3),
                batch(lowStock, "LATER", today.plusDays(91), 8),
                batch(atMinimum, "AT-MINIMUM", today.plusDays(91), 5)));

        InventoryAlerts alerts = service.alerts("shop-17").block();

        assertThat(alerts.nearExpiryDays()).isEqualTo(90);
        assertThat(alerts.lowStock())
                .extracting(InventoryAlerts.LowStock::medicineName)
                .containsExactlyInAnyOrder("Sample A", "Sample C");
        assertThat(alerts.lowStock())
                .filteredOn(item -> item.medicineId().equals(lowStock.id()))
                .singleElement()
                .satisfies(item -> assertThat(item.availableQuantity()).isEqualTo(11));
        assertThat(alerts.expired())
                .singleElement()
                .satisfies(item -> {
                    assertThat(item.batchNumber()).isEqualTo("EXPIRED");
                    assertThat(item.quantityOnHand()).isEqualTo(50);
                });
        assertThat(alerts.nearExpiry())
                .singleElement()
                .satisfies(item -> assertThat(item.batchNumber()).isEqualTo("NEAR"));
    }

    @Test
    void negativeNearExpiryConfigurationIsRejected() {
        assertThatThrownBy(() -> new InventoryAlertService(medicineRepository, batchRepository, -1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private static Medicine medicine(String name, int minimumStock) {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        return new Medicine(UUID.randomUUID(), "shop-17", name, "made-up ingredient",
                "10 mg", "Tablet", false, minimumStock, now, now);
    }

    private static StockBatch batch(Medicine medicine, String number, LocalDate expiry, int quantity) {
        return new StockBatch(UUID.randomUUID(), "shop-17", medicine.id(), UUID.randomUUID(), number, expiry,
                10, 10, 100, quantity, new BigDecimal("2.50"), new BigDecimal("3.00"),
                Instant.parse("2026-01-01T00:00:00Z"), "owner");
    }
}
