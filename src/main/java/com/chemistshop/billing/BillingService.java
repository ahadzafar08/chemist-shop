package com.chemistshop.billing;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Optional;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.chemistshop.medicines.Medicine;
import com.chemistshop.medicines.MedicineRepository;
import com.chemistshop.purchases.StockBatch;
import com.chemistshop.purchases.StockBatchRepository;
import org.springframework.http.HttpStatus;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class BillingService {

    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");

    private final BillRepository billRepository;
    private final BillLineRepository lineRepository;
    private final PaymentRepository paymentRepository;
    private final StockBatchRepository batchRepository;
    private final MedicineRepository medicineRepository;
    private final BillReturnRepository returnRepository;
    private final BillReturnLineRepository returnLineRepository;
    private final BillRefundRepository refundRepository;
    private final DatabaseClient databaseClient;

    public BillingService(
            BillRepository billRepository,
            BillLineRepository lineRepository,
            PaymentRepository paymentRepository,
            StockBatchRepository batchRepository,
            MedicineRepository medicineRepository,
            BillReturnRepository returnRepository,
            BillReturnLineRepository returnLineRepository,
            BillRefundRepository refundRepository,
            DatabaseClient databaseClient) {
        this.billRepository = billRepository;
        this.lineRepository = lineRepository;
        this.paymentRepository = paymentRepository;
        this.batchRepository = batchRepository;
        this.medicineRepository = medicineRepository;
        this.returnRepository = returnRepository;
        this.returnLineRepository = returnLineRepository;
        this.refundRepository = refundRepository;
        this.databaseClient = databaseClient;
    }

    @Transactional
    public Mono<BillView> createDraft(String shopId, String username, BillInput input) {
        return Flux.fromIterable(input.items())
                .concatMap(item -> validateLine(shopId, item))
                .collectList()
                .flatMap(lines -> ensureCombinedQuantitiesAreAvailable(shopId, lines)
                        .then(Mono.defer(() -> {
                    BigDecimal total = lines.stream()
                            .map(BillLine::lineTotal)
                            .reduce(BigDecimal.ZERO, BigDecimal::add);
                    if (total.compareTo(MAX_AMOUNT) > 0) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, "The bill total exceeds the supported amount."));
                    }
                    return billRepository.save(Bill.draft(shopId, total, username, Instant.now()))
                            .flatMap(bill -> lineRepository.saveAll(lines.stream()
                                            .map(line -> line.forBill(bill.id(), line.medicineId()))
                                            .toList())
                                    .collectList()
                            .map(savedLines -> new BillView(bill, savedLines, null, List.of(), null)));
                        })));
    }

    @Transactional
    public Mono<BillView> confirm(String shopId, UUID id, String username, PaymentMethod method) {
        return billRepository.findForUpdate(id, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .flatMap(bill -> lineRepository.findAllByBillId(bill.id()).collectList()
                        .flatMap(lines -> {
                            if (bill.status() == BillStatus.CONFIRMED) {
                                return view(bill, shopId);
                            }
                            if (bill.status() != BillStatus.DRAFT) {
                                return Mono.error(new ResponseStatusException(
                                        HttpStatus.CONFLICT, "Only draft bills can be confirmed."));
                            }
                            if (lines.isEmpty()) {
                                return Mono.error(new ResponseStatusException(
                                        HttpStatus.CONFLICT, "A bill must contain at least one item."));
                            }
                            return applyStockChanges(shopId, lines)
                                    .then(nextBillNumber(shopId))
                                    .flatMap(number -> {
                                        Instant confirmedAt = Instant.now();
                                        Bill confirmed = bill.confirmed(number, username, method, confirmedAt);
                                        return billRepository.save(confirmed)
                                                .flatMap(savedBill -> paymentRepository.save(
                                                        Payment.received(savedBill, username, method, confirmedAt))
                                                        .thenReturn(savedBill));
                                    })
                                    .flatMap(confirmed -> view(confirmed, shopId));
                        }));
    }

    public Flux<BillView> list(String shopId) {
        return billRepository.findAllByShopId(shopId)
                .concatMap(bill -> view(bill, shopId));
    }

    public Mono<BillView> get(String shopId, UUID id) {
        return billRepository.findByIdAndShopId(id, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .flatMap(bill -> view(bill, shopId));
    }

    private Mono<BillLine> validateLine(String shopId, BillLineInput input) {
        return batchRepository.findByIdAndShopId(input.stockBatchId(), shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "A selected stock batch is unavailable.")))
                .flatMap(batch -> {
                    if (batch.expiryDate().isBefore(LocalDate.now())) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.CONFLICT, "The selected batch is expired."));
                    }
                    return medicineRepository.findByIdAndShopId(batch.medicineId(), shopId)
                            .switchIfEmpty(Mono.error(new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST, "A selected medicine is unavailable.")))
                            .flatMap(medicine -> validateSaleUnits(medicine, batch, input)
                                    .flatMap(ignored -> {
                                        int quantity = input.packQuantity() * batch.packSize()
                                                + input.looseQuantity();
                                        if (batch.quantityOnHand() < quantity) {
                                            return Mono.error(new ResponseStatusException(
                                                    HttpStatus.CONFLICT,
                                                    "The selected batch has insufficient stock."));
                                        }
                                        BigDecimal lineTotal = batch.mrpPerUnit()
                                                .multiply(BigDecimal.valueOf(quantity));
                                        if (lineTotal.compareTo(MAX_AMOUNT) > 0) {
                                            return Mono.error(new ResponseStatusException(
                                                    HttpStatus.BAD_REQUEST,
                                                    "A bill item exceeds the supported amount."));
                                        }
                                        return Mono.just(BillLine.from(input, medicine.brandName(),
                                                batch.batchNumber(), batch.packSize(), batch.mrpPerUnit())
                                                .forBill(null, medicine.id()));
                                    }));
                });
    }

    private Mono<Medicine> validateSaleUnits(
            Medicine medicine,
            StockBatch batch,
            BillLineInput input) {
        long quantity = (long) input.packQuantity() * batch.packSize() + input.looseQuantity();
        if (quantity == 0) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Enter at least one pack or loose unit."));
        }
        if (quantity > Integer.MAX_VALUE) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "The requested quantity is too large."));
        }
        if (input.looseQuantity() > 0 && !medicine.allowLooseSale()) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "This medicine can only be sold in complete packs."));
        }
        return Mono.just(medicine);
    }

    private Mono<Void> ensureCombinedQuantitiesAreAvailable(String shopId, List<BillLine> lines) {
        Map<UUID, Long> requested = new LinkedHashMap<>();
        for (BillLine line : lines) {
            requested.merge(line.stockBatchId(), (long) line.quantity(), Long::sum);
        }
        return Flux.fromIterable(requested.entrySet())
                .concatMap(entry -> batchRepository.findByIdAndShopId(entry.getKey(), shopId)
                        .switchIfEmpty(Mono.error(new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, "A selected stock batch is unavailable.")))
                        .flatMap(batch -> batch.quantityOnHand() < entry.getValue()
                                ? Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                                        "The selected batch has insufficient stock for all bill lines."))
                                : Mono.empty()))
                .then();
    }

    private Mono<Void> applyStockChanges(String shopId, List<BillLine> lines) {
        return Flux.fromIterable(lines)
                .concatMap(line -> batchRepository.findForUpdate(line.stockBatchId(), shopId)
                        .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                                "A selected stock batch is no longer available.")))
                        .flatMap(batch -> validateBatchForConfirmation(shopId, line, batch)
                                .flatMap(ignored -> batchRepository.save(
                                        batch.withQuantityOnHand(batch.quantityOnHand() - line.quantity())))))
                .then();
    }

    private Mono<StockBatch> validateBatchForConfirmation(String shopId, BillLine line, StockBatch batch) {
        if (!batch.medicineId().equals(line.medicineId())
                || batch.expiryDate().isBefore(LocalDate.now())
                || batch.quantityOnHand() < line.quantity()) {
            return Mono.error(new ResponseStatusException(
                    HttpStatus.CONFLICT, "The selected batch is expired or has insufficient stock."));
        }
        return medicineRepository.findByIdAndShopId(line.medicineId(), shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(
                        HttpStatus.CONFLICT, "A selected medicine is no longer available.")))
                .flatMap(medicine -> {
                    if (!medicine.allowLooseSale() && line.looseQuantity() > 0) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.CONFLICT, "This medicine is now restricted to complete packs."));
                    }
                    return Mono.just(batch);
                });
    }

    private Mono<String> nextBillNumber(String shopId) {
        return databaseClient.sql("""
                        INSERT INTO shop_bill_sequences (shop_id, next_number)
                        VALUES (:shopId, 2)
                        ON CONFLICT (shop_id) DO UPDATE
                        SET next_number = shop_bill_sequences.next_number + 1
                        RETURNING next_number - 1 AS allocated_number
                        """)
                .bind("shopId", shopId)
                .map((row, metadata) -> row.get("allocated_number", Long.class))
                .one()
                .map(number -> "BILL-%06d".formatted(number));
    }

    private Mono<BillView> view(Bill bill, String shopId) {
        Mono<List<BillLine>> items = lineRepository.findAllByBillIdAndShopId(bill.id(), shopId).collectList();
        Mono<Optional<Payment>> payment = paymentRepository.findByBillIdAndShopId(bill.id(), shopId)
                .map(Optional::of)
                .defaultIfEmpty(Optional.empty());
        Mono<List<BillReturnView>> returns = returnRepository.findAllByBillIdAndShopId(bill.id(), shopId)
                .concatMap(billReturn -> Mono.zip(
                                returnLineRepository.findAllByReturnId(billReturn.id()).collectList(),
                                refundRepository.findByReturnIdAndShopId(billReturn.id(), shopId))
                        .map(result -> new BillReturnView(billReturn, result.getT1(), result.getT2())))
                .collectList();
        Mono<Optional<BillRefund>> cancellationRefund =
                refundRepository.findCancellationByBillIdAndShopId(bill.id(), shopId)
                        .map(Optional::of)
                        .defaultIfEmpty(Optional.empty());
        return Mono.zip(items, payment, returns, cancellationRefund)
                .map(result -> new BillView(bill, result.getT1(), result.getT2().orElse(null),
                        result.getT3(), result.getT4().orElse(null)));
    }
}
