package com.chemistshop.billing;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Mono;

public interface PaymentRepository extends ReactiveCrudRepository<Payment, UUID> {

    @Query("""
            SELECT py.* FROM payments py
            JOIN bills b ON b.id = py.bill_id
            WHERE py.bill_id = :billId AND b.shop_id = :shopId
            """)
    Mono<Payment> findByBillIdAndShopId(UUID billId, String shopId);

    @Query("""
            SELECT py.* FROM payments py
            JOIN bills b ON b.id = py.bill_id
            WHERE b.shop_id = :shopId
            """)
    reactor.core.publisher.Flux<Payment> findAllByShopId(String shopId);

    @Query("""
            DELETE FROM payments py
            USING bills b
            WHERE py.bill_id = b.id AND b.shop_id = :shopId
            """)
    Mono<Void> deleteAllByShopId(String shopId);
}
