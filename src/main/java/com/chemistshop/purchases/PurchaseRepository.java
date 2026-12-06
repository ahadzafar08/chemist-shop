package com.chemistshop.purchases;

import java.util.UUID;

import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface PurchaseRepository extends ReactiveCrudRepository<Purchase, UUID> {

    @Query("""
            SELECT EXISTS (
                SELECT 1 FROM purchases
                WHERE shop_id = :shopId
                  AND lower(btrim(supplier_name)) = lower(btrim(:supplierName))
                  AND lower(btrim(supplier_bill_number)) = lower(btrim(:supplierBillNumber))
            )
            """)
    Mono<Boolean> hasSupplierBill(String shopId, String supplierName, String supplierBillNumber);

    @Query("""
            SELECT * FROM purchases
            WHERE shop_id = :shopId
            ORDER BY created_at DESC, id
            """)
    Flux<Purchase> findAllByShopId(String shopId);

    @Query("SELECT * FROM purchases WHERE id = :id AND shop_id = :shopId FOR UPDATE")
    Mono<Purchase> findForUpdate(UUID id, String shopId);

    Mono<Purchase> findByIdAndShopId(UUID id, String shopId);

    @Query("DELETE FROM purchases WHERE shop_id = :shopId")
    Mono<Void> deleteAllByShopId(String shopId);
}
