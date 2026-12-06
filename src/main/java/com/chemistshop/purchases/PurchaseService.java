package com.chemistshop.purchases;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.chemistshop.medicines.MedicineRepository;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class PurchaseService {

    private final PurchaseRepository purchaseRepository;
    private final PurchaseLineRepository lineRepository;
    private final StockBatchRepository batchRepository;
    private final MedicineRepository medicineRepository;

    public PurchaseService(
            PurchaseRepository purchaseRepository,
            PurchaseLineRepository lineRepository,
            StockBatchRepository batchRepository,
            MedicineRepository medicineRepository) {
        this.purchaseRepository = purchaseRepository;
        this.lineRepository = lineRepository;
        this.batchRepository = batchRepository;
        this.medicineRepository = medicineRepository;
    }

    @Transactional
    public Mono<PurchaseView> create(String shopId, String username, PurchaseInput input) {
        return purchaseRepository.hasSupplierBill(shopId, input.supplierName(), input.supplierBillNumber())
                .flatMap(duplicate -> duplicate
                        ? Mono.error(duplicateBill())
                        : validateLines(shopId, input.items()))
                .flatMap(lines -> {
                    Instant now = Instant.now();
                    return purchaseRepository.save(Purchase.draft(shopId, input, username, now))
                            .flatMap(purchase -> {
                                List<PurchaseLine> purchaseLines = lines.stream()
                                        .map(line -> line.forPurchase(purchase.id()))
                                        .toList();
                                return lineRepository.saveAll(purchaseLines).collectList()
                                        .map(savedLines -> new PurchaseView(purchase, savedLines));
                            });
                })
                .onErrorMap(DuplicateKeyException.class, error -> duplicateBill());
    }

    @Transactional
    public Mono<PurchaseView> confirm(String shopId, UUID id, String username) {
        return purchaseRepository.findForUpdate(id, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .flatMap(purchase -> lineRepository.findAllByPurchaseId(purchase.id()).collectList()
                        .flatMap(lines -> {
                            if (purchase.status() == PurchaseStatus.CONFIRMED) {
                                return Mono.just(new PurchaseView(purchase, lines));
                            }
                            Instant confirmedAt = Instant.now();
                            return batchRepository.saveAll(lines.stream()
                                            .map(line -> StockBatch.received(purchase, line, username, confirmedAt))
                                            .toList())
                                    .collectList()
                                    .flatMap(savedBatches -> purchaseRepository.save(
                                                    purchase.confirmedBy(username, confirmedAt))
                                            .map(confirmed -> new PurchaseView(confirmed, lines)));
                        }));
    }

    public Flux<PurchaseView> list(String shopId) {
        return purchaseRepository.findAllByShopId(shopId)
                .concatMap(purchase -> view(purchase, shopId));
    }

    public Mono<PurchaseView> get(String shopId, UUID id) {
        return purchaseRepository.findByIdAndShopId(id, shopId)
                .switchIfEmpty(Mono.error(new ResponseStatusException(HttpStatus.NOT_FOUND)))
                .flatMap(purchase -> view(purchase, shopId));
    }

    public Flux<StockBatch> batches(String shopId) {
        return batchRepository.findAllByShopId(shopId);
    }

    private Mono<List<PurchaseLine>> validateLines(String shopId, List<PurchaseLineInput> inputs) {
        return Flux.fromIterable(inputs)
                .concatMap(input -> {
                    long units = (long) input.packSize() * input.packs();
                    if (units > Integer.MAX_VALUE) {
                        return Mono.error(new ResponseStatusException(
                                HttpStatus.BAD_REQUEST, "Pack quantity is too large"));
                    }
                    return medicineRepository.findByIdAndShopId(input.medicineId(), shopId)
                            .switchIfEmpty(Mono.error(new ResponseStatusException(
                                    HttpStatus.BAD_REQUEST, "A selected medicine is unavailable")))
                            .map(ignored -> PurchaseLine.draft(input, (int) units));
                })
                .collectList();
    }

    private Mono<PurchaseView> view(Purchase purchase, String shopId) {
        return lineRepository.findAllByPurchaseIdAndShopId(purchase.id(), shopId)
                .collectList()
                .map(lines -> new PurchaseView(purchase, lines));
    }

    private static ResponseStatusException duplicateBill() {
        return new ResponseStatusException(
                HttpStatus.CONFLICT, "That supplier bill number is already recorded for this supplier.");
    }
}
