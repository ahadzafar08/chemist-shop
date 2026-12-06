package com.chemistshop.purchases;

import java.time.Instant;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class StockManagementService {

    private final StockBatchRepository batchRepository;
    private final StockAdjustmentRepository adjustmentRepository;

    public StockManagementService(
            StockBatchRepository batchRepository,
            StockAdjustmentRepository adjustmentRepository) {
        this.batchRepository = batchRepository;
        this.adjustmentRepository = adjustmentRepository;
    }

    @Transactional
    public Mono<StockAdjustment> adjust(
            String shopId, UUID batchId, String username, StockAdjustmentInput input) {
        if (input.newQuantity() < 0) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Stock quantity cannot be negative."));
        }
        if (input.reason() == null || input.reason().isBlank()) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "An adjustment reason is required."));
        }
        return batchRepository.findForUpdate(batchId, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .flatMap(batch -> {
                    if (batch.quantityOnHand() == input.newQuantity()) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, "The new quantity must differ from the current quantity."));
                    }
                    Instant adjustedAt = Instant.now();
                    StockAdjustment adjustment = StockAdjustment.create(shopId, batchId,
                            batch.quantityOnHand(), input, username, adjustedAt);
                    return batchRepository.save(batch.withQuantityOnHand(input.newQuantity()))
                            .flatMap(savedBatch -> adjustmentRepository.save(adjustment));
                });
    }

    public Flux<StockAdjustment> history(String shopId, UUID batchId) {
        return batchRepository.findByIdAndShopId(batchId, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .thenMany(adjustmentRepository.findAllByShopIdAndBatchId(shopId, batchId));
    }
}
