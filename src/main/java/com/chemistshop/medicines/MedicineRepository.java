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

    Mono<Void> deleteAllByShopId(String shopId);
}
