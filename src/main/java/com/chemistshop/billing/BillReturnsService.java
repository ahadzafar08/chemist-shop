package com.chemistshop.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.chemistshop.purchases.StockBatch;
import com.chemistshop.purchases.StockBatchRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class BillReturnsService {

    private final BillRepository billRepository;
    private final BillLineRepository lineRepository;
    private final PaymentRepository paymentRepository;
    private final BillReturnRepository returnRepository;
    private final BillReturnLineRepository returnLineRepository;
    private final BillRefundRepository refundRepository;
    private final StockBatchRepository batchRepository;

    public BillReturnsService(
            BillRepository billRepository,
            BillLineRepository lineRepository,
            PaymentRepository paymentRepository,
            BillReturnRepository returnRepository,
            BillReturnLineRepository returnLineRepository,
            BillRefundRepository refundRepository,
            StockBatchRepository batchRepository) {
        this.billRepository = billRepository;
        this.lineRepository = lineRepository;
        this.paymentRepository = paymentRepository;
        this.returnRepository = returnRepository;
        this.returnLineRepository = returnLineRepository;
        this.refundRepository = refundRepository;
        this.batchRepository = batchRepository;
    }

    @Transactional
    public Mono<BillReturnView> returnPacks(
            String shopId,
            UUID billId,
            String username,
            BillReturnInput input) {
        return billRepository.findForUpdate(billId, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .flatMap(bill -> returnRepository.findByShopIdAndIdempotencyKey(shopId, input.idempotencyKey())
                        .flatMap(existing -> replay(existing, bill, input, shopId))
                        .switchIfEmpty(Mono.defer(() -> createReturn(bill, shopId, username, input))));
    }

    @Transactional
    public Mono<BillView> cancel(String shopId, UUID billId, String username, String reason) {
        return billRepository.findForUpdate(billId, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .flatMap(bill -> {
                    if (bill.status() != BillStatus.CONFIRMED) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.CONFLICT, "Only a confirmed bill can be cancelled."));
                    }
                    return returnRepository.existsByBillIdAndShopId(bill.id(), shopId)
                            .flatMap(hasReturns -> {
                                if (hasReturns) {
                                    return Mono.error(new ResponseStatusException(
                                            HttpStatus.CONFLICT, "A bill with returns cannot be cancelled."));
                                }
                                return paymentRepository.findByBillIdAndShopId(bill.id(), shopId)
                                        .switchIfEmpty(Mono.error(new ResponseStatusException(
                                                HttpStatus.CONFLICT, "The bill has no payment to refund.")))
                                        .flatMap(payment -> lineRepository.findAllByBillIdAndShopId(
                                                        bill.id(), shopId)
                                                .collectList()
                                                .flatMap(lines -> restoreStock(shopId, lines)
                                                        .then(Mono.defer(() -> {
                                                            Instant now = Instant.now();
                                                            Bill cancelled = bill.cancelled(username, reason, now);
                                                            return billRepository.save(cancelled)
                                                                    .then(refundRepository.save(BillRefund.cancellation(
                                                                            bill, payment, username, now)))
                                                                    .thenReturn(cancelled);
                                                        })))
                                                .flatMap(cancelled -> loadBillView(cancelled, shopId)));
                            });
                });
    }

    private Mono<BillReturnView> replay(
            BillReturn existing,
            Bill bill,
            BillReturnInput input,
            String shopId) {
        if (!existing.billId().equals(bill.id()) || !existing.reason().equals(input.reason().trim())) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.CONFLICT, "The idempotency key was already used for a different return."));
        }
        return loadReturnView(existing, shopId).flatMap(existingView -> {
            Map<UUID, Integer> previous = new HashMap<>();
            for (BillReturnLine line : existingView.items()) {
                previous.put(line.billLineId(), line.packQuantity());
            }
            Map<UUID, Integer> requested = new HashMap<>();
            for (BillReturnLineInput line : input.items()) {
                if (requested.put(line.billLineId(), line.packQuantity()) != null) {
                    return Mono.error(new ResponseStatusException(
                            HttpStatus.CONFLICT, "A bill item can only appear once in a return."));
                }
            }
            if (!previous.equals(requested)) {
                return Mono.error(new ResponseStatusException(
                        HttpStatus.CONFLICT, "The idempotency key was already used for a different return."));
            }
            return Mono.just(existingView);
        });
    }

    private Mono<BillReturnView> createReturn(
            Bill bill,
            String shopId,
            String username,
            BillReturnInput input) {
        if (bill.status() != BillStatus.CONFIRMED) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.CONFLICT, "Only a confirmed bill can be returned."));
        }
        Set<UUID> requestedLines = new HashSet<>();
        for (BillReturnLineInput item : input.items()) {
            if (!requestedLines.add(item.billLineId())) {
                return Mono.error(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "A bill item can only appear once in a return."));
            }
        }

        return Mono.zip(
                        lineRepository.findAllByBillIdAndShopId(bill.id(), shopId)
                                .collectMap(BillLine::id),
                        paymentRepository.findByBillIdAndShopId(bill.id(), shopId)
                                .switchIfEmpty(Mono.error(new ResponseStatusException(
                                        HttpStatus.CONFLICT, "The bill has no payment to refund."))),
                        refundRepository.refundedAmount(bill.id(), shopId).defaultIfEmpty(BigDecimal.ZERO))
                .flatMap(context -> validateReturnLines(
                        shopId, input.items(), context.getT1())
                        .collectList()
                        .flatMap(plans -> {
                            BigDecimal refundAmount = plans.stream()
                                    .map(ReturnPlan::refundAmount)
                                    .reduce(BigDecimal.ZERO, BigDecimal::add);
                            BigDecimal remainingPaid = context.getT2().amount().subtract(context.getT3());
                            if (refundAmount.compareTo(remainingPaid) > 0) {
                                return Mono.error(new ResponseStatusException(
                                        HttpStatus.CONFLICT, "The requested refund exceeds the amount still paid."));
                            }
                            Instant now = Instant.now();
                            BillReturn billReturn = BillReturn.recorded(shopId, bill.id(),
                                    input.idempotencyKey(), input.reason().trim(), username, now, refundAmount);
                            return applyReturnedStock(shopId, plans)
                                    .then(returnRepository.save(billReturn))
                                    .flatMap(savedReturn -> Flux.fromIterable(plans)
                                            .concatMap(plan -> returnLineRepository.save(
                                                    BillReturnLine.recorded(savedReturn, plan.soldLine(),
                                                            plan.packQuantity(), plan.units(), plan.refundAmount())))
                                            .then(refundRepository.save(
                                                    BillRefund.returned(savedReturn, username, now)))
                                            .then(loadReturnView(savedReturn, shopId)));
                        }));
    }

    private Flux<ReturnPlan> validateReturnLines(
            String shopId,
            List<BillReturnLineInput> requested,
            Map<UUID, BillLine> soldLines) {
        return Flux.fromIterable(requested)
                .concatMap(item -> {
                    BillLine soldLine = soldLines.get(item.billLineId());
                    if (soldLine == null) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, "A return item does not belong to this bill."));
                    }
                    if (soldLine.packQuantity() < 1) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.CONFLICT, "Only complete packs originally sold as packs can be returned."));
                    }
                    long units = (long) item.packQuantity() * soldLine.packSize();
                    if (units > Integer.MAX_VALUE) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, "The return quantity is too large."));
                    }
                    return returnLineRepository.returnedPackQuantity(soldLine.id(), shopId)
                            .defaultIfEmpty(0L)
                            .flatMap(alreadyReturned -> {
                                if (alreadyReturned + item.packQuantity() > soldLine.packQuantity()) {
                                    return Mono.error(new ResponseStatusException(
                                            HttpStatus.CONFLICT,
                                            "Total returned packs cannot exceed the packs sold."));
                                }
                                return batchRepository.findForUpdate(soldLine.stockBatchId(), shopId)
                                        .switchIfEmpty(Mono.error(new ResponseStatusException(
                                                HttpStatus.CONFLICT,
                                                "The original stock batch is no longer available.")))
                                        .flatMap(batch -> {
                                            if (batch.expiryDate().isBefore(LocalDate.now())) {
                                                return Mono.error(new ResponseStatusException(
                                                        HttpStatus.CONFLICT, "Expired items cannot be returned."));
                                            }
                                            BigDecimal amount = soldLine.unitPrice()
                                                    .multiply(BigDecimal.valueOf(units));
                                            return Mono.just(new ReturnPlan(
                                                    soldLine, item.packQuantity(), (int) units, amount));
                                        });
                            });
                });
    }

    private Mono<Void> applyReturnedStock(String shopId, List<ReturnPlan> plans) {
        return Flux.fromIterable(plans)
                .concatMap(plan -> batchRepository.findForUpdate(plan.soldLine().stockBatchId(), shopId)
                        .switchIfEmpty(Mono.error(new ResponseStatusException(
                                HttpStatus.CONFLICT, "The original stock batch is no longer available.")))
                        .flatMap(batch -> saveStockIncrease(batch, plan.units())))
                .then();
    }

    private Mono<Void> restoreStock(String shopId, List<BillLine> lines) {
        return Flux.fromIterable(lines)
                .concatMap(line -> batchRepository.findForUpdate(line.stockBatchId(), shopId)
                        .switchIfEmpty(Mono.error(new ResponseStatusException(
                                HttpStatus.CONFLICT, "The original stock batch is no longer available.")))
                        .flatMap(batch -> saveStockIncrease(batch, line.quantity())))
                .then();
    }

    private Mono<StockBatch> saveStockIncrease(StockBatch batch, int quantity) {
        long updatedQuantity = (long) batch.quantityOnHand() + quantity;
        if (updatedQuantity > Integer.MAX_VALUE) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.CONFLICT, "The returned quantity exceeds the batch's stock limit."));
        }
        return batchRepository.save(batch.withQuantityOnHand((int) updatedQuantity));
    }

    private Mono<BillReturnView> loadReturnView(BillReturn billReturn, String shopId) {
        return Mono.zip(returnLineRepository.findAllByReturnId(billReturn.id()).collectList(),
                        refundRepository.findByReturnIdAndShopId(billReturn.id(), shopId))
                .map(result -> new BillReturnView(billReturn, result.getT1(), result.getT2()));
    }

    private Mono<BillView> loadBillView(Bill bill, String shopId) {
        Mono<List<BillLine>> items = lineRepository.findAllByBillIdAndShopId(bill.id(), shopId).collectList();
        Mono<Payment> payment = paymentRepository.findByBillIdAndShopId(bill.id(), shopId);
        Mono<List<BillReturnView>> returns = returnRepository.findAllByBillIdAndShopId(bill.id(), shopId)
                .concatMap(billReturn -> loadReturnView(billReturn, shopId))
                .collectList();
        Mono<BillRefund> cancellation = refundRepository.findCancellationByBillIdAndShopId(bill.id(), shopId);
        return Mono.zip(items, payment, returns, cancellation)
                .map(result -> new BillView(bill, result.getT1(), result.getT2(), result.getT3(), result.getT4()));
    }

    private record ReturnPlan(BillLine soldLine, int packQuantity, int units, BigDecimal refundAmount) {
    }
}
