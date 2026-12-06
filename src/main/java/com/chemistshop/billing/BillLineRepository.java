package com.chemistshop.billing;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

public interface BillLineRepository extends ReactiveCrudRepository<BillLine, UUID> {

    @Query("SELECT * FROM bill_lines WHERE bill_id = :billId ORDER BY id")
    Flux<BillLine> findAllByBillId(UUID billId);

    @Query("""
            SELECT bl.* FROM bill_lines bl
            JOIN bills b ON b.id = bl.bill_id
            WHERE b.shop_id = :shopId AND bl.bill_id = :billId
            ORDER BY bl.id
            """)
    Flux<BillLine> findAllByBillIdAndShopId(UUID billId, String shopId);

    @Query("""
            DELETE FROM bill_lines bl
            USING bills b
            WHERE bl.bill_id = b.id AND b.shop_id = :shopId
            """)
    reactor.core.publisher.Mono<Void> deleteAllByShopId(String shopId);
}
