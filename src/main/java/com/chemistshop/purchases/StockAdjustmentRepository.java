package com.chemistshop.purchases;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

public interface StockAdjustmentRepository extends ReactiveCrudRepository<StockAdjustment, UUID> {

    @Query("""
            SELECT * FROM stock_adjustments
            WHERE shop_id = :shopId AND stock_batch_id = :batchId
            ORDER BY adjusted_at DESC, id DESC
            """)
    Flux<StockAdjustment> findAllByShopIdAndBatchId(String shopId, UUID batchId);

    @Query("DELETE FROM stock_adjustments WHERE shop_id = :shopId")
    reactor.core.publisher.Mono<Void> deleteAllByShopId(String shopId);
}
