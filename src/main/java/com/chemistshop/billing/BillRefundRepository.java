package com.chemistshop.billing;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface BillRefundRepository extends ReactiveCrudRepository<BillRefund, UUID> {

    @Query("""
            SELECT * FROM bill_refunds
            WHERE bill_id = :billId AND shop_id = :shopId AND refund_type = 'CANCELLATION'
            """)
    Mono<BillRefund> findCancellationByBillIdAndShopId(UUID billId, String shopId);

    @Query("""
            SELECT * FROM bill_refunds
            WHERE return_id = :returnId AND shop_id = :shopId
            """)
    Mono<BillRefund> findByReturnIdAndShopId(UUID returnId, String shopId);

    @Query("""
            SELECT COALESCE(SUM(amount), 0)
            FROM bill_refunds
            WHERE bill_id = :billId AND shop_id = :shopId
            """)
    Mono<java.math.BigDecimal> refundedAmount(UUID billId, String shopId);

    @Query("""
            DELETE FROM bill_refunds
            WHERE shop_id = :shopId
            """)
    Mono<Void> deleteAllByShopId(String shopId);

    @Query("SELECT * FROM bill_refunds WHERE bill_id = :billId AND shop_id = :shopId")
    Flux<BillRefund> findAllByBillIdAndShopId(UUID billId, String shopId);
}
