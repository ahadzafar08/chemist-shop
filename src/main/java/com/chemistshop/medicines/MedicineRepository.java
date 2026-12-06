package com.chemistshop.medicines;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface MedicineRepository extends ReactiveCrudRepository<Medicine, UUID> {

    @Query("""
            SELECT * FROM medicines
            WHERE shop_id = :shopId
              AND (LOWER(brand_name) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(composition) LIKE LOWER(CONCAT('%', :query, '%')))
            ORDER BY brand_name, id
            """)
    Flux<Medicine> search(String shopId, String query);

    Mono<Medicine> findByIdAndShopId(UUID id, String shopId);

    @Query("""
            SELECT * FROM medicines
            WHERE shop_id = :shopId
              AND lower(btrim(brand_name)) = lower(btrim(:brandName))
              AND lower(btrim(composition)) = lower(btrim(:composition))
              AND lower(btrim(strength)) = lower(btrim(:strength))
              AND lower(btrim(dosage_form)) = lower(btrim(:dosageForm))
            """)
    Flux<Medicine> findExactMatch(
            String shopId, String brandName, String composition, String strength, String dosageForm);

    Mono<Void> deleteAllByShopId(String shopId);
}
