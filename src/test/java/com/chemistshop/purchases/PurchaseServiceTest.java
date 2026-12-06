package com.chemistshop.purchases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.chemistshop.medicines.Medicine;
import com.chemistshop.medicines.MedicineRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class PurchaseServiceTest {

    private final PurchaseRepository purchaseRepository = org.mockito.Mockito.mock(PurchaseRepository.class);
    private final PurchaseLineRepository lineRepository = org.mockito.Mockito.mock(PurchaseLineRepository.class);
    private final StockBatchRepository batchRepository = org.mockito.Mockito.mock(StockBatchRepository.class);
    private final MedicineRepository medicineRepository = org.mockito.Mockito.mock(MedicineRepository.class);
    private final PurchaseService service = new PurchaseService(
            purchaseRepository, lineRepository, batchRepository, medicineRepository);

    @Test
    void createsDraftAndConvertsPacksToSmallestUnitsWithoutReceivingStock() {
        UUID medicineId = UUID.randomUUID();
        UUID purchaseId = UUID.randomUUID();
        when(purchaseRepository.hasSupplierBill("shop-17", "Supplier A", "INV-4")).thenReturn(Mono.just(false));
        when(medicineRepository.findByIdAndShopId(medicineId, "shop-17"))
                .thenReturn(Mono.just(medicine(medicineId)));
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(invocation -> {
            Purchase purchase = invocation.getArgument(0);
            return Mono.just(new Purchase(purchaseId, purchase.shopId(), purchase.supplierName(),
                    purchase.supplierBillNumber(), purchase.supplierBillDate(), purchase.status(),
                    purchase.createdBy(), purchase.createdAt(), null, null));
        });
        when(lineRepository.saveAll(any(Iterable.class))).thenAnswer(invocation ->
                Flux.fromIterable((Iterable<PurchaseLine>) invocation.getArgument(0))
                        .map(line -> new PurchaseLine(UUID.randomUUID(), line.purchaseId(), line.medicineId(),
                                line.batchNumber(), line.expiryDate(), line.packSize(), line.packs(),
                                line.unitsReceived(), line.purchasePricePerUnit(), line.mrpPerUnit())));

        PurchaseView result = service.create("shop-17", "owner", input(medicineId, 10, 5)).block();

        assertThat(result).isNotNull();
        assertThat(result.purchase().status()).isEqualTo(PurchaseStatus.DRAFT);
        assertThat(result.purchase().shopId()).isEqualTo("shop-17");
        assertThat(result.items()).singleElement().satisfies(item -> {
            assertThat(item.purchaseId()).isEqualTo(purchaseId);
            assertThat(item.unitsReceived()).isEqualTo(50);
            assertThat(item.purchasePricePerUnit()).isEqualByComparingTo("2.50");
        });
        verify(batchRepository, never()).saveAll(any(Iterable.class));
    }

    @Test
    void refusesDuplicateSupplierBillNumber() {
        UUID medicineId = UUID.randomUUID();
        when(purchaseRepository.hasSupplierBill("shop-17", "Supplier A", "INV-4")).thenReturn(Mono.just(true));

        assertThatThrownBy(() -> service.create("shop-17", "owner", input(medicineId, 10, 5)).block())
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.CONFLICT));
        verify(purchaseRepository, never()).save(any(Purchase.class));
    }

    @Test
    void rejectsMedicineFromAnotherShopAndOverflowingUnitConversion() {
        UUID medicineId = UUID.randomUUID();
        when(purchaseRepository.hasSupplierBill("shop-17", "Supplier A", "INV-4")).thenReturn(Mono.just(false));
        when(medicineRepository.findByIdAndShopId(medicineId, "shop-17")).thenReturn(Mono.empty());

        assertThatThrownBy(() -> service.create("shop-17", "owner", input(medicineId, 10, 5)).block())
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));

        PurchaseInput overflow = new PurchaseInput("Supplier A", "INV-4", LocalDate.parse("2026-10-01"),
                List.of(new PurchaseLineInput(medicineId, "LOT-1", LocalDate.parse("2028-10-01"),
                        Integer.MAX_VALUE, 2, new BigDecimal("2.50"), new BigDecimal("3.00"))));
        assertThatThrownBy(() -> service.create("shop-17", "owner", overflow).block())
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void confirmsStockOnceAndRepeatedConfirmationDoesNotCreateAnotherBatch() {
        UUID medicineId = UUID.randomUUID();
        UUID purchaseId = UUID.randomUUID();
        UUID lineId = UUID.randomUUID();
        Purchase draft = purchase(purchaseId, PurchaseStatus.DRAFT);
        PurchaseLine line = line(lineId, purchaseId, medicineId);
        Purchase confirmed = draft.confirmedBy("owner", Instant.parse("2026-01-01T00:00:00Z"));
        when(purchaseRepository.findForUpdate(purchaseId, "shop-17")).thenReturn(Mono.just(draft));
        when(lineRepository.findAllByPurchaseId(purchaseId)).thenReturn(Flux.just(line));
        when(batchRepository.saveAll(any(Iterable.class))).thenAnswer(invocation ->
                Flux.fromIterable((Iterable<StockBatch>) invocation.getArgument(0))
                        .map(batch -> new StockBatch(UUID.randomUUID(), batch.shopId(), batch.medicineId(),
                                batch.purchaseLineId(), batch.batchNumber(), batch.expiryDate(), batch.packSize(),
                                batch.packsReceived(), batch.initialQuantity(), batch.quantityOnHand(),
                                batch.purchasePricePerUnit(), batch.mrpPerUnit(), batch.receivedAt(), batch.receivedBy())));
        when(purchaseRepository.save(any(Purchase.class))).thenReturn(Mono.just(confirmed));

        PurchaseView result = service.confirm("shop-17", purchaseId, "owner").block();

        assertThat(result.purchase().status()).isEqualTo(PurchaseStatus.CONFIRMED);
        verify(batchRepository).saveAll(any(Iterable.class));
        verify(purchaseRepository).save(any(Purchase.class));

        when(purchaseRepository.findForUpdate(purchaseId, "shop-17")).thenReturn(Mono.just(confirmed));
        PurchaseView repeated = service.confirm("shop-17", purchaseId, "owner").block();
        assertThat(repeated.purchase().status()).isEqualTo(PurchaseStatus.CONFIRMED);
        verify(batchRepository).saveAll(any(Iterable.class));
    }

    @Test
    void confirmationCannotAccessPurchaseFromAnotherShop() {
        UUID purchaseId = UUID.randomUUID();
        when(purchaseRepository.findForUpdate(purchaseId, "shop-17")).thenReturn(Mono.empty());

        assertThatThrownBy(() -> service.confirm("shop-17", purchaseId, "owner").block())
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
    }

    private static PurchaseInput input(UUID medicineId, int packSize, int packs) {
        return new PurchaseInput("Supplier A", "INV-4", LocalDate.parse("2026-10-01"),
                List.of(new PurchaseLineInput(medicineId, "LOT-1", LocalDate.parse("2028-10-01"),
                        packSize, packs, new BigDecimal("2.50"), new BigDecimal("3.00"))));
    }

    private static Medicine medicine(UUID id) {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        return new Medicine(id, "shop-17", "Sample", "made-up ingredient", "10 mg", "Tablet", false,
                0, now, now);
    }

    private static Purchase purchase(UUID id, PurchaseStatus status) {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        return new Purchase(id, "shop-17", "Supplier A", "INV-4", LocalDate.parse("2026-10-01"),
                status, "owner", now, status == PurchaseStatus.CONFIRMED ? "owner" : null,
                status == PurchaseStatus.CONFIRMED ? now : null);
    }

    private static PurchaseLine line(UUID lineId, UUID purchaseId, UUID medicineId) {
        return new PurchaseLine(lineId, purchaseId, medicineId, "LOT-1", LocalDate.parse("2028-10-01"),
                10, 5, 50, new BigDecimal("2.50"), new BigDecimal("3.00"));
    }
}
