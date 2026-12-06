package com.chemistshop.purchases;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.chemistshop.medicines.Medicine;
import com.chemistshop.medicines.MedicineRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

@Service
public class InventoryAlertService {

    private final MedicineRepository medicineRepository;
    private final StockBatchRepository batchRepository;
    private final int nearExpiryDays;

    public InventoryAlertService(
            MedicineRepository medicineRepository,
            StockBatchRepository batchRepository,
            @Value("${chemist-shop.inventory.near-expiry-days:90}") int nearExpiryDays) {
        if (nearExpiryDays < 0) {
            throw new IllegalArgumentException("Near-expiry period must not be negative.");
        }
        this.medicineRepository = medicineRepository;
        this.batchRepository = batchRepository;
        this.nearExpiryDays = nearExpiryDays;
    }

    public Mono<InventoryAlerts> alerts(String shopId) {
        LocalDate today = LocalDate.now();
        LocalDate nearExpiryDate = today.plusDays(nearExpiryDays);
        return Mono.zip(
                        medicineRepository.search(shopId, "").collectList(),
                        batchRepository.findAllByShopId(shopId).collectList())
                .map(data -> calculate(data.getT1(), data.getT2(), today, nearExpiryDate));
    }

    private InventoryAlerts calculate(
            List<Medicine> medicines, List<StockBatch> batches, LocalDate today, LocalDate nearExpiryDate) {
        Map<UUID, Medicine> medicineById = new HashMap<>();
        Map<UUID, Long> availableByMedicine = new HashMap<>();
        medicines.forEach(medicine -> {
            medicineById.put(medicine.id(), medicine);
            availableByMedicine.put(medicine.id(), 0L);
        });

        List<InventoryAlerts.Expiry> expired = new ArrayList<>();
        List<InventoryAlerts.Expiry> nearExpiry = new ArrayList<>();
        for (StockBatch batch : batches) {
            if (batch.quantityOnHand() <= 0) {
                continue;
            }
            Medicine medicine = medicineById.get(batch.medicineId());
            String medicineName = medicine == null ? "Medicine" : medicine.brandName();
            if (batch.expiryDate().isBefore(today)) {
                expired.add(expiry(batch, medicineName));
            } else {
                availableByMedicine.merge(batch.medicineId(), (long) batch.quantityOnHand(), Long::sum);
                if (!batch.expiryDate().isAfter(nearExpiryDate)) {
                    nearExpiry.add(expiry(batch, medicineName));
                }
            }
        }

        List<InventoryAlerts.LowStock> lowStock = medicines.stream()
                .filter(medicine -> medicine.minimumStockQuantity() > 0)
                .filter(medicine -> availableByMedicine.getOrDefault(medicine.id(), 0L)
                        < medicine.minimumStockQuantity())
                .map(medicine -> new InventoryAlerts.LowStock(
                        medicine.id(), medicine.brandName(),
                        availableByMedicine.getOrDefault(medicine.id(), 0L), medicine.minimumStockQuantity()))
                .toList();
        return new InventoryAlerts(nearExpiryDays, lowStock, List.copyOf(expired), List.copyOf(nearExpiry));
    }

    private static InventoryAlerts.Expiry expiry(StockBatch batch, String medicineName) {
        return new InventoryAlerts.Expiry(batch.id(), batch.medicineId(), medicineName,
                batch.batchNumber(), batch.expiryDate(), batch.quantityOnHand());
    }
}
