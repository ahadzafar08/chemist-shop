package com.chemistshop.medicines;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "MEDICINE_DB_INTEGRATION", matches = "true")
class MedicineRepositoryIntegrationTest {

    @Autowired
    private MedicineService service;

    @Autowired
    private MedicineRepository repository;

    private final String shopId = "integration-" + UUID.randomUUID();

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
        repository.deleteAllByShopId(shopId).block();
    }

    @Test
    void migrationAndShopScopedCatalogOperationsWorkAgainstPostgres() {
        Medicine created = service.create(shopId,
                new MedicineInput("Sample Brand", "made-up ingredient", "10 mg", "Tablet", false)).block();

        assertThat(created).isNotNull();
        assertThat(created.allowLooseSale()).isFalse();
        assertThat(created.minimumStockQuantity()).isZero();
        assertThat(service.search(shopId, "sample brand").collectList().block())
                .extracting(Medicine::id)
                .containsExactly(created.id());
        assertThat(service.search(shopId, "made-up").collectList().block())
                .extracting(Medicine::id)
                .containsExactly(created.id());
        assertThat(service.search("another-shop", "sample").collectList().block()).isEmpty();

        Medicine updated = service.update(shopId, created.id(),
                new MedicineInput("Updated Brand", "made-up ingredient", "20 mg", "Capsule", true)).block();
        assertThat(updated.brandName()).isEqualTo("Updated Brand");
        assertThat(updated.allowLooseSale()).isTrue();
        assertThat(service.search(shopId, "updated").collectList().block())
                .extracting(Medicine::id)
                .containsExactly(created.id());
    }
}
