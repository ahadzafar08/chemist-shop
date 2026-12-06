package com.chemistshop.purchases;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface StockBatchRepository extends ReactiveCrudRepository<StockBatch, UUID> {

    @Query("""
            SELECT * FROM stock_batches
            WHERE shop_id = :shopId
            ORDER BY expiry_date, id
            """)
    Flux<StockBatch> findAllByShopId(String shopId);

    @Query("SELECT * FROM stock_batches WHERE shop_id = :shopId AND id = :id")
    Mono<StockBatch> findByIdAndShopId(UUID id, String shopId);

    @Query("SELECT * FROM stock_batches WHERE shop_id = :shopId AND id = :id FOR UPDATE")
    Mono<StockBatch> findForUpdate(UUID id, String shopId);

    @Query("DELETE FROM stock_batches WHERE shop_id = :shopId")
    Mono<Void> deleteAllByShopId(String shopId);
}
