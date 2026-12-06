package com.chemistshop.billing;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface BillReturnLineRepository extends ReactiveCrudRepository<BillReturnLine, UUID> {

    Flux<BillReturnLine> findAllByReturnId(UUID returnId);

    @Query("""
            SELECT COALESCE(SUM(brl.pack_quantity), 0)
            FROM bill_return_lines brl
            JOIN bill_returns br ON br.id = brl.return_id
            WHERE brl.bill_line_id = :billLineId AND br.shop_id = :shopId
            """)
    Mono<Long> returnedPackQuantity(UUID billLineId, String shopId);

    @Query("""
            DELETE FROM bill_return_lines brl
            USING bill_returns br
            WHERE brl.return_id = br.id AND br.shop_id = :shopId
            """)
    Mono<Void> deleteAllByShopId(String shopId);
}
