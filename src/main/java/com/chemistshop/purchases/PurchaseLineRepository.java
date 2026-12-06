package com.chemistshop.purchases;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PurchaseLineRepository extends ReactiveCrudRepository<PurchaseLine, UUID> {

    @Query("SELECT * FROM purchase_lines WHERE purchase_id = :purchaseId ORDER BY id")
    Flux<PurchaseLine> findAllByPurchaseId(UUID purchaseId);

    @Query("""
            SELECT pl.* FROM purchase_lines pl
            JOIN purchases p ON p.id = pl.purchase_id
            WHERE p.shop_id = :shopId AND pl.purchase_id = :purchaseId
            """)
    Flux<PurchaseLine> findAllByPurchaseIdAndShopId(UUID purchaseId, String shopId);

    @Query("""
            DELETE FROM purchase_lines pl
            USING purchases p
            WHERE pl.purchase_id = p.id AND p.shop_id = :shopId
            """)
    Mono<Void> deleteAllByShopId(String shopId);
}
