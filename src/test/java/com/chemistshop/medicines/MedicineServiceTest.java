package com.chemistshop.medicines;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Instant;
import java.util.UUID;

import jakarta.validation.Validation;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

class MedicineServiceTest {

    private final MedicineRepository repository = org.mockito.Mockito.mock(MedicineRepository.class);
    private final MedicineService service = new MedicineService(repository);

    @BeforeEach
    void setUp() {
        when(repository.save(any(Medicine.class))).thenAnswer(invocation -> {
            Medicine medicine = invocation.getArgument(0);
            UUID id = medicine.id() == null ? UUID.randomUUID() : medicine.id();
            return Mono.just(new Medicine(id, medicine.shopId(), medicine.brandName(),
                    medicine.composition(), medicine.strength(), medicine.dosageForm(), medicine.allowLooseSale(),
                    medicine.minimumStockQuantity(), medicine.createdAt(), medicine.updatedAt()));
        });
    }

    @Test
    void createStoresNormalizedMedicineWithinAuthenticatedShop() {
        Medicine created = service.create("shop-17", input("  PainAway ", "  acetaminophen ", "500 mg", "Tablet"))
                .block();

        assertThat(created).isNotNull();
        assertThat(created.shopId()).isEqualTo("shop-17");
        assertThat(created.brandName()).isEqualTo("PainAway");
        assertThat(created.composition()).isEqualTo("acetaminophen");
        assertThat(created.id()).isNotNull();
    }

    @Test
    void searchAlwaysScopesByShopAndSearchTerm() {
        when(repository.search("shop-17", "pain")).thenReturn(Flux.empty());

        assertThat(service.search("shop-17", " pain ").collectList().block()).isEmpty();

        verify(repository).search("shop-17", "pain");
    }

    @Test
    void updateFindsMedicineWithinShopAndPreservesCreationTime() {
        UUID id = UUID.randomUUID();
        Instant createdAt = Instant.parse("2026-01-01T00:00:00Z");
        Medicine existing = new Medicine(id, "shop-17", "Old Name", "ingredient", "10 mg", "Tablet", false,
                12, createdAt, createdAt);
        when(repository.findByIdAndShopId(id, "shop-17")).thenReturn(Mono.just(existing));

        Medicine updated = service.update("shop-17", id, input("New Name", "ingredient", "20 mg", "Capsule"))
                .block();

        assertThat(updated).isNotNull();
        assertThat(updated.id()).isEqualTo(id);
        assertThat(updated.shopId()).isEqualTo("shop-17");
        assertThat(updated.brandName()).isEqualTo("New Name");
        assertThat(updated.minimumStockQuantity()).isEqualTo(12);
        assertThat(updated.createdAt()).isEqualTo(createdAt);
        verify(repository).findByIdAndShopId(id, "shop-17");
    }

    @Test
    void minimumStockLevelIsShopScopedAndCannotBeNegative() {
        UUID id = UUID.randomUUID();
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        Medicine existing = new Medicine(id, "shop-17", "Sample", "ingredient", "10 mg", "Tablet", false,
                0, now, now);
        when(repository.findByIdAndShopId(id, "shop-17")).thenReturn(Mono.just(existing));

        Medicine updated = service.setMinimumStockQuantity("shop-17", id, 15).block();

        assertThat(updated.minimumStockQuantity()).isEqualTo(15);
        assertThatThrownBy(() -> service.setMinimumStockQuantity("shop-17", id, -1).block())
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void updateCannotFindOrChangeMedicineFromAnotherShop() {
        UUID id = UUID.randomUUID();
        when(repository.findByIdAndShopId(eq(id), eq("shop-17"))).thenReturn(Mono.empty());

        assertThatThrownBy(() -> service.update("shop-17", id, input("Other", "ingredient", "1 mg", "Tablet"))
                .block())
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
        verify(repository).findByIdAndShopId(id, "shop-17");
    }

    @Test
    void requiredMedicineFieldsAreValidated() {
        try (var validatorFactory = Validation.buildDefaultValidatorFactory()) {
            var violations = validatorFactory.getValidator().validate(
                    new MedicineInput(" ", "", "10 mg", "", false));

            assertThat(violations).hasSize(3);
        }
    }

    private static MedicineInput input(String brand, String composition, String strength, String form) {
        return new MedicineInput(brand, composition, strength, form, false);
    }
}
