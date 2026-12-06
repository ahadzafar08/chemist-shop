package com.chemistshop.purchases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.chemistshop.medicines.Medicine;
import com.chemistshop.medicines.MedicineInput;
import com.chemistshop.medicines.MedicineRepository;
import com.chemistshop.medicines.MedicineService;
import org.springframework.web.server.ResponseStatusException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "PURCHASE_DB_INTEGRATION", matches = "true")
class PurchaseRepositoryIntegrationTest {

    @Autowired
    private PurchaseService purchaseService;

    @Autowired
    private PurchaseRepository purchaseRepository;

    @Autowired
    private PurchaseLineRepository lineRepository;

    @Autowired
    private StockBatchRepository batchRepository;

    @Autowired
    private StockAdjustmentRepository adjustmentRepository;

    @Autowired
    private StockManagementService stockManagementService;

    @Autowired
    private MedicineRepository medicineRepository;

    @Autowired
    private MedicineService medicineService;

    private final String shopId = "purchase-integration-" + UUID.randomUUID();

    @BeforeAll
    static void requireDisposableDatabase() {
        String r2dbcUrl = System.getenv("SPRING_R2DBC_URL");
        String flywayUrl = System.getenv("SPRING_FLYWAY_URL");
        if (!"chemist_test".equals(System.getenv("CHEMIST_DB_NAME"))
                || r2dbcUrl == null
                || !r2dbcUrl.matches("r2dbc:postgresql://127\\.0\\.0\\.1:(?!5433)[0-9]+/chemist_test")
                || flywayUrl == null
                || !flywayUrl.matches("jdbc:postgresql://127\\.0\\.0\\.1:(?!5433)[0-9]+/chemist_test")) {
            throw new IllegalStateException(
                    "Integration test requires a disposable chemist_test database on a non-application port.");
        }
    }

    @AfterEach
    void removeTestRows() {
        removeShopRows(shopId);
        removeShopRows(shopId + "-other");
    }

    @Test
    void purchaseAddsNoStockUntilConfirmationAndConfirmationIsIdempotent() {
        Medicine medicine = medicineService.create(shopId,
                new MedicineInput("Sample", "made-up ingredient", "10 mg", "Tablet", false)).block();
        PurchaseView draft = purchaseService.create(shopId, "owner", input("Supplier A", "INV-001",
                List.of(line(medicine.id(), "LOT-1", 10, 5)))).block();

        assertThat(draft.purchase().status()).isEqualTo(PurchaseStatus.DRAFT);
        assertThat(draft.items()).singleElement().extracting(PurchaseLine::unitsReceived).isEqualTo(50);
        assertThat(batchRepository.findAllByShopId(shopId).collectList().block()).isEmpty();

        PurchaseView confirmed = purchaseService.confirm(shopId, draft.purchase().id(), "owner").block();
        assertThat(confirmed.purchase().status()).isEqualTo(PurchaseStatus.CONFIRMED);
        assertThat(batchRepository.findAllByShopId(shopId).collectList().block())
                .singleElement()
                .satisfies(batch -> {
                    assertThat(batch.quantityOnHand()).isEqualTo(50);
                    assertThat(batch.initialQuantity()).isEqualTo(50);
                    assertThat(batch.purchasePricePerUnit()).isEqualByComparingTo("2.50");
                });

        purchaseService.confirm(shopId, draft.purchase().id(), "owner").block();
        assertThat(batchRepository.findAllByShopId(shopId).count().block()).isEqualTo(1);
    }

    @Test
    void supplierBillDuplicateIsCaseInsensitiveAndScopedToSupplierAndShop() {
        Medicine medicine = medicineService.create(shopId,
                new MedicineInput("Sample", "made-up ingredient", "10 mg", "Tablet", false)).block();
        PurchaseInput initial = input("Supplier A", "INV-002", List.of(line(medicine.id(), "LOT-2", 5, 2)));
        purchaseService.create(shopId, "owner", initial).block();

        assertThatThrownBy(() -> purchaseService.create(shopId, "owner",
                input(" supplier a ", " inv-002 ", List.of(line(medicine.id(), "LOT-3", 5, 1)))).block())
                .hasMessageContaining("already recorded");

        PurchaseView otherSupplier = purchaseService.create(shopId, "owner",
                input("Supplier B", "INV-002", List.of(line(medicine.id(), "LOT-4", 5, 1)))).block();
        assertThat(otherSupplier.purchase().status()).isEqualTo(PurchaseStatus.DRAFT);

        String otherShopId = shopId + "-other";
        Medicine otherShopMedicine = medicineService.create(otherShopId,
                new MedicineInput("Sample", "made-up ingredient", "10 mg", "Tablet", false)).block();
        PurchaseView otherShopPurchase = purchaseService.create(otherShopId, "owner",
                input("Supplier A", "INV-002", List.of(line(otherShopMedicine.id(), "LOT-7", 5, 1)))).block();
        assertThat(otherShopPurchase.purchase().status()).isEqualTo(PurchaseStatus.DRAFT);
    }

    @Test
    void failedBatchWriteRollsBackEarlierBatchWritesAndPurchaseStatus() {
        Medicine firstMedicine = medicineService.create(shopId,
                new MedicineInput("Sample A", "made-up ingredient A", "10 mg", "Tablet", false)).block();
        Medicine secondMedicine = medicineService.create(shopId,
                new MedicineInput("Sample B", "made-up ingredient B", "20 mg", "Capsule", false)).block();
        PurchaseView draft = purchaseService.create(shopId, "owner", input("Supplier A", "INV-003", List.of(
                line(firstMedicine.id(), "LOT-5", 10, 1),
                line(secondMedicine.id(), "LOT-6", 10, 1)))).block();
        List<PurchaseLine> lines = lineRepository.findAllByPurchaseId(draft.purchase().id()).collectList().block();
        PurchaseLine lastLine = lines.get(lines.size() - 1);
        batchRepository.save(StockBatch.received(draft.purchase(), lastLine, "owner",
                draft.purchase().createdAt())).block();

        assertThatThrownBy(() -> purchaseService.confirm(shopId, draft.purchase().id(), "owner").block())
                .isInstanceOf(RuntimeException.class);

        assertThat(purchaseRepository.findByIdAndShopId(draft.purchase().id(), shopId).block().status())
                .isEqualTo(PurchaseStatus.DRAFT);
        assertThat(batchRepository.findAllByShopId(shopId).collectList().block())
                .singleElement()
                .satisfies(batch -> assertThat(batch.purchaseLineId()).isEqualTo(lastLine.id()));
    }

    @Test
    void ownerStockCorrectionPersistsAuditAndRejectsNegativeQuantity() {
        Medicine medicine = medicineService.create(shopId,
                new MedicineInput("Sample", "made-up ingredient", "10 mg", "Tablet", false)).block();
        medicine = medicineService.setMinimumStockQuantity(shopId, medicine.id(), 60).block();
        assertThat(medicineRepository.findByIdAndShopId(medicine.id(), shopId).block().minimumStockQuantity())
                .isEqualTo(60);
        PurchaseView purchase = purchaseService.create(shopId, "owner",
                input("Supplier A", "INV-004", List.of(line(medicine.id(), "LOT-8", 10, 5)))).block();
        purchaseService.confirm(shopId, purchase.purchase().id(), "owner").block();
        StockBatch batch = batchRepository.findAllByShopId(shopId).single().block();

        StockAdjustment adjustment = stockManagementService.adjust(shopId, batch.id(), "owner",
                new StockAdjustmentInput(25, "Physical count correction")).block();

        assertThat(batchRepository.findByIdAndShopId(batch.id(), shopId).block().quantityOnHand()).isEqualTo(25);
        assertThat(adjustment.previousQuantity()).isEqualTo(50);
        assertThat(adjustment.newQuantity()).isEqualTo(25);
        assertThat(adjustment.reason()).isEqualTo("Physical count correction");
        assertThat(adjustment.adjustedBy()).isEqualTo("owner");
        assertThat(adjustment.adjustedAt()).isNotNull();
        assertThat(stockManagementService.history(shopId, batch.id()).collectList().block())
                .singleElement()
                .satisfies(saved -> {
                    assertThat(saved.id()).isEqualTo(adjustment.id());
                    assertThat(saved.previousQuantity()).isEqualTo(adjustment.previousQuantity());
                    assertThat(saved.newQuantity()).isEqualTo(adjustment.newQuantity());
                    assertThat(saved.reason()).isEqualTo(adjustment.reason());
                    assertThat(saved.adjustedBy()).isEqualTo(adjustment.adjustedBy());
                });

        assertThatThrownBy(() -> stockManagementService.adjust(shopId, batch.id(), "owner",
                new StockAdjustmentInput(-1, "Invalid negative count")).block())
                .isInstanceOf(ResponseStatusException.class);
        assertThat(batchRepository.findByIdAndShopId(batch.id(), shopId).block().quantityOnHand()).isEqualTo(25);
        assertThat(stockManagementService.history(shopId, batch.id()).count().block()).isEqualTo(1);
        assertThatThrownBy(() -> stockManagementService.adjust(shopId + "-other", batch.id(), "other",
                new StockAdjustmentInput(10, "Other shop attempt")).block())
                .isInstanceOf(ResponseStatusException.class);
    }

    private static PurchaseInput input(String supplier, String billNumber, List<PurchaseLineInput> lines) {
        return new PurchaseInput(supplier, billNumber, LocalDate.parse("2026-10-01"), lines);
    }

    private static PurchaseLineInput line(UUID medicineId, String batch, int packSize, int packs) {
        return new PurchaseLineInput(medicineId, batch, LocalDate.parse("2028-10-01"), packSize, packs,
                new BigDecimal("2.50"), new BigDecimal("3.00"));
    }

    private void removeShopRows(String id) {
        adjustmentRepository.deleteAllByShopId(id).block();
        batchRepository.deleteAllByShopId(id).block();
        lineRepository.deleteAllByShopId(id).block();
        purchaseRepository.deleteAllByShopId(id).block();
        medicineRepository.deleteAllByShopId(id).block();
    }
}
