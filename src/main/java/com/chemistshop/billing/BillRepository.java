package com.chemistshop.billing;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface BillRepository extends ReactiveCrudRepository<Bill, UUID> {

    @Query("SELECT * FROM bills WHERE id = :id AND shop_id = :shopId FOR UPDATE")
    Mono<Bill> findForUpdate(UUID id, String shopId);

    @Query("SELECT * FROM bills WHERE id = :id AND shop_id = :shopId")
    Mono<Bill> findByIdAndShopId(UUID id, String shopId);

    @Query("""
            SELECT * FROM bills
            WHERE shop_id = :shopId
            ORDER BY created_at DESC, id
            """)
    Flux<Bill> findAllByShopId(String shopId);

    @Query("DELETE FROM bills WHERE shop_id = :shopId")
    Mono<Void> deleteAllByShopId(String shopId);
}
