package com.chemistshop.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.chemistshop.medicines.Medicine;
import com.chemistshop.medicines.MedicineRepository;
import com.chemistshop.medicines.MedicineService;
import com.chemistshop.purchases.Purchase;
import com.chemistshop.purchases.PurchaseInput;
import com.chemistshop.purchases.PurchaseLineInput;
import com.chemistshop.purchases.PurchaseRepository;
import com.chemistshop.purchases.PurchaseStatus;
import com.chemistshop.purchases.PurchaseService;
import com.chemistshop.purchases.PurchaseView;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class CsvImportServiceTest {

    private final MedicineRepository medicineRepository = org.mockito.Mockito.mock(MedicineRepository.class);
    private final PurchaseRepository purchaseRepository = org.mockito.Mockito.mock(PurchaseRepository.class);
    private final MedicineService medicineService = org.mockito.Mockito.mock(MedicineService.class);
    private final PurchaseService purchaseService = org.mockito.Mockito.mock(PurchaseService.class);
    private final CsvImportService service = new CsvImportService(
            medicineRepository, purchaseRepository, medicineService, purchaseService);
    private final String header = String.join(",", CsvImportParser.HEADERS);

    @Test
    void rejectsInvalidRowsBeforeLookingUpOrWritingShopData() {
        ImportResult result = service.importCsv("shop-a", "owner",
                (header + "\n,ingredient,10 mg,Tablet,Supplier A,INV-1,2026-03-16,LOT-1,"
                        + "2028-03-16,10,5,2.50,3.00\n").getBytes(StandardCharsets.UTF_8))
                .block();

        assertThat(result.imported()).isFalse();
        assertThat(result.problems()).singleElement()
                .satisfies(problem -> {
                    assertThat(problem.row()).isEqualTo(2);
                    assertThat(problem.message()).contains("brand_name is required");
                });
        verify(medicineRepository, never()).findExactMatch(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.anyString());
        verify(medicineService, never()).create(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
        verify(purchaseService, never()).create(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void rejectsAmbiguousExistingMedicineMatchesWithoutImportingAnything() {
        String csv = header + "\nSample,ingredient,10 mg,Tablet,Supplier A,INV-1,2026-03-16,"
                + "LOT-1,2028-03-16,10,5,2.50,3.00\n";
        Instant now = Instant.parse("2026-03-16T00:00:00Z");
        Medicine first = medicine(UUID.randomUUID(), now);
        Medicine second = medicine(UUID.randomUUID(), now);
        when(medicineRepository.findExactMatch("shop-a", "sample", "ingredient", "10 mg", "tablet"))
                .thenReturn(Flux.just(first, second));
        when(purchaseRepository.hasSupplierBill("shop-a", "supplier a", "inv-1")).thenReturn(Mono.just(false));

        ImportResult result = service.importCsv("shop-a", "owner", csv.getBytes(StandardCharsets.UTF_8)).block();

        assertThat(result.imported()).isFalse();
        assertThat(result.problems()).singleElement()
                .satisfies(problem -> assertThat(problem.message()).contains("More than one existing medicine"));
        verify(medicineService, never()).create(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
        verify(purchaseService, never()).create(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void reportsEveryRowForAnAlreadyRecordedSupplierBill() {
        String csv = header + "\nSample,ingredient,10 mg,Tablet,Supplier A,INV-1,2026-03-16,"
                + "LOT-1,2028-03-16,10,5,2.50,3.00\n"
                + "Sample,ingredient,10 mg,Tablet,Supplier A,INV-1,2026-03-16,"
                + "LOT-2,2028-03-16,10,2,2.50,3.00\n";
        when(medicineRepository.findExactMatch("shop-a", "sample", "ingredient", "10 mg", "tablet"))
                .thenReturn(Flux.empty());
        when(purchaseRepository.hasSupplierBill("shop-a", "supplier a", "inv-1")).thenReturn(Mono.just(true));

        ImportResult result = service.importCsv("shop-a", "owner", csv.getBytes(StandardCharsets.UTF_8)).block();

        assertThat(result.imported()).isFalse();
        assertThat(result.problems()).extracting(ImportProblem::row).containsExactly(2, 3);
        verify(medicineService, never()).create(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.any());
        verify(purchaseService, never()).create(
                org.mockito.ArgumentMatchers.anyString(), org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.any());
    }

    @Test
    void groupsRowsForOneSupplierBillAndConfirmsAllImportedBatches() {
        String csv = header + "\nSample,ingredient,10 mg,Tablet,Supplier A,INV-1,2026-03-16,"
                + "LOT-1,2028-03-16,10,5,2.50,3.00\n"
                + "Sample,ingredient,10 mg,Tablet,Supplier A,INV-1,2026-03-16,"
                + "LOT-2,2028-03-16,10,2,2.50,3.00\n";
        UUID medicineId = UUID.randomUUID();
        UUID purchaseId = UUID.randomUUID();
        Instant now = Instant.parse("2026-03-16T00:00:00Z");
        Medicine medicine = medicine(medicineId, now);
        PurchaseView purchase = new PurchaseView(new Purchase(
                purchaseId, "shop-a", "Supplier A", "INV-1", LocalDate.parse("2026-03-16"),
                PurchaseStatus.DRAFT, "owner", now, null, null), List.of());
        when(medicineRepository.findExactMatch("shop-a", "sample", "ingredient", "10 mg", "tablet"))
                .thenReturn(Flux.empty(), Flux.empty());
        when(purchaseRepository.hasSupplierBill("shop-a", "supplier a", "inv-1")).thenReturn(Mono.just(false));
        when(medicineService.create(eq("shop-a"), any())).thenReturn(Mono.just(medicine));
        when(purchaseService.create(eq("shop-a"), eq("owner"), any(PurchaseInput.class)))
                .thenReturn(Mono.just(purchase));
        when(purchaseService.confirm("shop-a", purchaseId, "owner")).thenReturn(Mono.just(purchase));

        ImportResult result = service.importCsv("shop-a", "owner", csv.getBytes(StandardCharsets.UTF_8)).block();

        assertThat(result.imported()).isTrue();
        assertThat(result.importedMedicines()).isEqualTo(1);
        assertThat(result.importedBatches()).isEqualTo(2);
        assertThat(result.problems()).isEmpty();
        org.mockito.ArgumentCaptor<PurchaseInput> input =
                org.mockito.ArgumentCaptor.forClass(PurchaseInput.class);
        verify(purchaseService).create(eq("shop-a"), eq("owner"), input.capture());
        assertThat(input.getValue().items()).hasSize(2);
        assertThat(input.getValue().items()).extracting(PurchaseLineInput::batchNumber)
                .containsExactly("LOT-1", "LOT-2");
        verify(purchaseService).confirm("shop-a", purchaseId, "owner");
    }

    private static Medicine medicine(UUID id, Instant now) {
        return new Medicine(id, "shop-a", "Sample", "ingredient", "10 mg", "Tablet", false, 0, now, now);
    }
}
