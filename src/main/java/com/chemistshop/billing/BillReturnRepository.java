package com.chemistshop.billing;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface BillReturnRepository extends ReactiveCrudRepository<BillReturn, UUID> {

    @Query("""
            SELECT * FROM bill_returns
            WHERE shop_id = :shopId AND idempotency_key = :idempotencyKey
            """)
    Mono<BillReturn> findByShopIdAndIdempotencyKey(String shopId, UUID idempotencyKey);

    @Query("""
            SELECT * FROM bill_returns
            WHERE bill_id = :billId AND shop_id = :shopId
            ORDER BY returned_at, id
            """)
    Flux<BillReturn> findAllByBillIdAndShopId(UUID billId, String shopId);

    @Query("""
            SELECT EXISTS (
                SELECT 1 FROM bill_returns
                WHERE bill_id = :billId AND shop_id = :shopId
            )
            """)
    Mono<Boolean> existsByBillIdAndShopId(UUID billId, String shopId);

    @Query("""
            DELETE FROM bill_returns
            WHERE shop_id = :shopId
            """)
    Mono<Void> deleteAllByShopId(String shopId);
}
