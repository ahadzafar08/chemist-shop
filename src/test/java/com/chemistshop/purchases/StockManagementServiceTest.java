package com.chemistshop.purchases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

class StockManagementServiceTest {

    private final StockBatchRepository batchRepository = org.mockito.Mockito.mock(StockBatchRepository.class);
    private final StockAdjustmentRepository adjustmentRepository =
            org.mockito.Mockito.mock(StockAdjustmentRepository.class);
    private final StockManagementService service =
            new StockManagementService(batchRepository, adjustmentRepository);

    @Test
    void adjustsQuantityAndRecordsReasonUserAndPreviousValue() {
        UUID batchId = UUID.randomUUID();
        StockBatch batch = batch(batchId, 20);
        when(batchRepository.findForUpdate(batchId, "shop-17")).thenReturn(Mono.just(batch));
        when(batchRepository.save(any(StockBatch.class))).thenAnswer(invocation ->
                Mono.just(invocation.getArgument(0)));
        when(adjustmentRepository.save(any(StockAdjustment.class))).thenAnswer(invocation -> {
            StockAdjustment adjustment = invocation.getArgument(0);
            return Mono.just(new StockAdjustment(UUID.randomUUID(), adjustment.shopId(),
                    adjustment.stockBatchId(), adjustment.previousQuantity(), adjustment.newQuantity(),
                    adjustment.reason(), adjustment.adjustedBy(), adjustment.adjustedAt()));
        });

        StockAdjustment result = service.adjust("shop-17", batchId, "owner",
                new StockAdjustmentInput(13, "Counted stock on shelf")).block();

        assertThat(result.previousQuantity()).isEqualTo(20);
        assertThat(result.newQuantity()).isEqualTo(13);
        assertThat(result.reason()).isEqualTo("Counted stock on shelf");
        assertThat(result.adjustedBy()).isEqualTo("owner");
        assertThat(result.adjustedAt()).isNotNull();
        verify(batchRepository).save(any(StockBatch.class));
        verify(adjustmentRepository).save(any(StockAdjustment.class));
    }

    @Test
    void rejectsNegativeAndUnchangedQuantitiesWithoutSaving() {
        UUID batchId = UUID.randomUUID();
        when(batchRepository.findForUpdate(batchId, "shop-17")).thenReturn(Mono.just(batch(batchId, 20)));

        assertBadRequest(batchId, new StockAdjustmentInput(-1, "Invalid count"));
        assertBadRequest(batchId, new StockAdjustmentInput(20, "No quantity change"));

        verify(batchRepository, never()).save(any(StockBatch.class));
        verify(adjustmentRepository, never()).save(any(StockAdjustment.class));
    }

    @Test
    void cannotAdjustBatchOutsideShop() {
        UUID batchId = UUID.randomUUID();
        when(batchRepository.findForUpdate(batchId, "shop-17")).thenReturn(Mono.empty());

        assertThatThrownBy(() -> service.adjust("shop-17", batchId, "owner",
                new StockAdjustmentInput(10, "Attempt")).block())
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
        verify(batchRepository, never()).save(any(StockBatch.class));
    }

    private void assertBadRequest(UUID batchId, StockAdjustmentInput input) {
        assertThatThrownBy(() -> service.adjust("shop-17", batchId, "owner", input).block())
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode())
                        .isEqualTo(HttpStatus.BAD_REQUEST));
    }

    private static StockBatch batch(UUID id, int quantity) {
        Instant now = Instant.parse("2026-01-01T00:00:00Z");
        return new StockBatch(id, "shop-17", UUID.randomUUID(), UUID.randomUUID(), "LOT-1",
                LocalDate.parse("2028-10-01"), 10, 2, 20, quantity, new BigDecimal("2.50"),
                new BigDecimal("3.00"), now, "owner");
    }
}
