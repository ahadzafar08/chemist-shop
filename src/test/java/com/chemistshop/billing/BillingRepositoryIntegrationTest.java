package com.chemistshop.billing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import com.chemistshop.medicines.Medicine;
import com.chemistshop.medicines.MedicineInput;
import com.chemistshop.medicines.MedicineRepository;
import com.chemistshop.medicines.MedicineService;
import com.chemistshop.purchases.PurchaseInput;
import com.chemistshop.purchases.PurchaseLineInput;
import com.chemistshop.purchases.PurchaseLineRepository;
import com.chemistshop.purchases.PurchaseRepository;
import com.chemistshop.purchases.PurchaseService;
import com.chemistshop.purchases.StockBatch;
import com.chemistshop.purchases.StockBatchRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Mono;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "BILLING_DB_INTEGRATION", matches = "true")
class BillingRepositoryIntegrationTest {

    @Autowired
    private BillingService billingService;

    @Autowired
    private MedicineService medicineService;

    @Autowired
    private PurchaseService purchaseService;

    @Autowired
    private BillRepository billRepository;

    @Autowired
    private BillLineRepository billLineRepository;

    @Autowired
    private PaymentRepository paymentRepository;

    @Autowired
    private BillReturnRepository returnRepository;

    @Autowired
    private BillReturnLineRepository returnLineRepository;

    @Autowired
    private BillRefundRepository refundRepository;

    @Autowired
    private BillReturnsService returnsService;

    @Autowired
    private StockBatchRepository batchRepository;

    @Autowired
    private PurchaseRepository purchaseRepository;

    @Autowired
    private PurchaseLineRepository purchaseLineRepository;

    @Autowired
    private MedicineRepository medicineRepository;

    private final String shopId = "billing-integration-" + UUID.randomUUID();

    @BeforeAll
    static void requireDisposableDatabase() {
        String r2dbcUrl = System.getenv("SPRING_R2DBC_URL");
        String flywayUrl = System.getenv("SPRING_FLYWAY_URL");
        if (!"chemist_test".equals(System.getenv("CHEMIST_DB_NAME"))
                || r2dbcUrl == null
                || !r2dbcUrl.matches("r2dbc:postgresql://127\\.0\\.0\\.1:(?!5433)[0-9]+/chemist_test")
                || flywayUrl == null
                || !flywayUrl.matches("jdbc:postgresql://127\\.0\\.0\\.1:(?!5433)[0-9]+/chemist_test")) {
            throw new IllegalStateException(
                    "Integration test requires a disposable chemist_test database on a non-application port.");
        }
    }

    @AfterEach
    void removeTestRows() {
        refundRepository.deleteAllByShopId(shopId).block();
        returnLineRepository.deleteAllByShopId(shopId).block();
        returnRepository.deleteAllByShopId(shopId).block();
        paymentRepository.deleteAllByShopId(shopId).block();
        billLineRepository.deleteAllByShopId(shopId).block();
        billRepository.deleteAllByShopId(shopId).block();
        batchRepository.deleteAllByShopId(shopId).block();
        purchaseLineRepository.deleteAllByShopId(shopId).block();
        purchaseRepository.deleteAllByShopId(shopId).block();
        medicineRepository.deleteAllByShopId(shopId).block();
    }

    @Test
    void draftDoesNotChangeStockAndConfirmationCreatesOnePaymentAndSale() {
        TestStock stock = createStock(true, 10, 2, "2.50", LocalDate.now().plusYears(2));
        BillView draft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(stock.batch().id(), 3))).block();

        assertThat(draft.bill().status()).isEqualTo(BillStatus.DRAFT);
        assertThat(draft.bill().total()).isEqualByComparingTo("7.50");
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(20);

        BillView confirmed = billingService.confirm(shopId, draft.bill().id(), "staff-user", PaymentMethod.UPI)
                .block();
        assertThat(confirmed.bill().billNumber()).isEqualTo("BILL-000001");
        assertThat(confirmed.payment().amount()).isEqualByComparingTo("7.50");
        assertThat(confirmed.payment().paymentMethod()).isEqualTo(PaymentMethod.UPI);
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(17);

        BillView retried = billingService.confirm(
                shopId, draft.bill().id(), "staff-user", PaymentMethod.CARD).block();
        assertThat(retried.payment().paymentMethod()).isEqualTo(PaymentMethod.UPI);
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(17);
        assertThat(paymentRepository.findByBillIdAndShopId(draft.bill().id(), shopId).block()).isNotNull();
        BillView reprintedOne = billingService.get(shopId, draft.bill().id()).block();
        BillView reprintedTwo = billingService.get(shopId, draft.bill().id()).block();
        assertThat(reprintedOne.bill().id()).isEqualTo(reprintedTwo.bill().id());
        assertThat(billRepository.findAllByShopId(shopId).count().block()).isEqualTo(1);
        assertThat(paymentRepository.findAllByShopId(shopId).count().block()).isEqualTo(1);
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(17);
        assertThatThrownBy(() -> billingService.get(shopId + "-other", draft.bill().id()).block())
                .isInstanceOf(ResponseStatusException.class);

        BillView secondDraft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(stock.batch().id(), 1))).block();
        BillView secondSale = billingService.confirm(
                shopId, secondDraft.bill().id(), "staff-user", PaymentMethod.CASH).block();
        assertThat(secondSale.bill().billNumber()).isEqualTo("BILL-000002");
    }

    @Test
    void disabledLooseSalesRequireCompletePacksAndExpiredBatchesCannotBeSold() {
        TestStock packStock = createStock(false, 10, 2, "3.00", LocalDate.now().plusYears(2));
        assertThatThrownBy(() -> billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(packStock.batch().id(), 1))).block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("complete packs");

        BillView packDraft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(packStock.batch().id(), 1, 0))).block();
        BillView soldPack = billingService.confirm(
                shopId, packDraft.bill().id(), "staff-user", PaymentMethod.CASH).block();
        assertThat(soldPack.bill().total()).isEqualByComparingTo("30.00");

        TestStock expired = createStock(true, 1, 5, "1.00", LocalDate.now().minusDays(1));
        assertThatThrownBy(() -> billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(expired.batch().id(), 1))).block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("expired");
    }

    @Test
    void saleCanSplitAcrossBatchesAndUsesEachBatchPrice() {
        TestStock first = createStock(true, 1, 5, "2.00", LocalDate.now().plusMonths(3));
        TestStock second = createStock(true, 1, 5, "3.00", LocalDate.now().plusMonths(6), first.medicine());

        BillView draft = billingService.createDraft(shopId, "staff-user", billInput(
                new BillLineInput(first.batch().id(), 3),
                new BillLineInput(second.batch().id(), 3))).block();

        assertThat(draft.bill().total()).isEqualByComparingTo("15.00");
        assertThat(draft.items()).extracting(BillLine::unitPrice)
                .containsExactlyInAnyOrder(new BigDecimal("2.00"), new BigDecimal("3.00"));
        billingService.confirm(shopId, draft.bill().id(), "staff-user", PaymentMethod.CARD).block();
        assertThat(batchRepository.findByIdAndShopId(first.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(2);
        assertThat(batchRepository.findByIdAndShopId(second.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(2);
    }

    @Test
    void concurrentSalesCannotOversellOneBatch() {
        TestStock stock = createStock(true, 1, 10, "1.00", LocalDate.now().plusYears(1));
        BillView first = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(stock.batch().id(), 7))).block();
        BillView second = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(stock.batch().id(), 7))).block();

        Mono<Boolean> firstResult = billingService.confirm(
                        shopId, first.bill().id(), "staff-user", PaymentMethod.CASH)
                .thenReturn(true)
                .onErrorReturn(false);
        Mono<Boolean> secondResult = billingService.confirm(
                        shopId, second.bill().id(), "staff-user", PaymentMethod.CASH)
                .thenReturn(true)
                .onErrorReturn(false);

        List<Boolean> results = Mono.zip(firstResult, secondResult)
                .map(tuple -> List.of(tuple.getT1(), tuple.getT2()))
                .block();
        assertThat(results).containsExactlyInAnyOrder(true, false);
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(3);
        assertThat(paymentRepository.findAllByShopId(shopId).count().block()).isEqualTo(1);
    }

    @Test
    void billNumbersRemainUniqueForConcurrentSalesInOneShop() {
        TestStock firstStock = createStock(true, 1, 3, "1.00", LocalDate.now().plusYears(1));
        TestStock secondStock = createStock(true, 1, 3, "1.00", LocalDate.now().plusYears(1));
        BillView firstDraft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(firstStock.batch().id(), 1))).block();
        BillView secondDraft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(secondStock.batch().id(), 1))).block();

        List<String> numbers = Mono.zip(
                        billingService.confirm(shopId, firstDraft.bill().id(), "staff-user", PaymentMethod.CASH),
                        billingService.confirm(shopId, secondDraft.bill().id(), "staff-user", PaymentMethod.UPI))
                .map(result -> List.of(result.getT1().bill().billNumber(), result.getT2().bill().billNumber()))
                .block();

        assertThat(numbers).containsExactlyInAnyOrder("BILL-000001", "BILL-000002");
    }

    @Test
    void draftRejectsMultipleLinesThatExceedOneBatchQuantity() {
        TestStock stock = createStock(true, 1, 5, "1.00", LocalDate.now().plusYears(1));

        assertThatThrownBy(() -> billingService.createDraft(shopId, "staff-user", billInput(
                new BillLineInput(stock.batch().id(), 3),
                new BillLineInput(stock.batch().id(), 3))).block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("insufficient stock");

        assertThat(billRepository.findAllByShopId(shopId).count().block()).isZero();
    }

    @Test
    void failedMultiBatchConfirmationRollsBackEarlierStockUpdatesAndPayment() {
        TestStock first = createStock(true, 1, 5, "2.00", LocalDate.now().plusYears(1));
        TestStock second = createStock(true, 1, 5, "2.00", LocalDate.now().plusYears(1), first.medicine());
        BillView draft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(first.batch().id(), 2),
                        new BillLineInput(second.batch().id(), 2))).block();
        List<BillLine> lines = billLineRepository.findAllByBillId(draft.bill().id()).collectList().block();
        BillLine lastLine = lines.get(lines.size() - 1);
        StockBatch lastBatch = batchRepository.findByIdAndShopId(lastLine.stockBatchId(), shopId).block();
        batchRepository.save(new StockBatch(lastBatch.id(), lastBatch.shopId(), lastBatch.medicineId(),
                lastBatch.purchaseLineId(), lastBatch.batchNumber(), LocalDate.now().minusDays(1),
                lastBatch.packSize(), lastBatch.packsReceived(), lastBatch.initialQuantity(),
                lastBatch.quantityOnHand(), lastBatch.purchasePricePerUnit(), lastBatch.mrpPerUnit(),
                lastBatch.receivedAt(), lastBatch.receivedBy())).block();

        assertThatThrownBy(() -> billingService.confirm(
                shopId, draft.bill().id(), "staff-user", PaymentMethod.CASH).block())
                .isInstanceOf(ResponseStatusException.class);

        StockBatch firstAfter = batchRepository.findByIdAndShopId(first.batch().id(), shopId).block();
        assertThat(firstAfter.quantityOnHand()).isEqualTo(5);
        assertThat(paymentRepository.findByBillIdAndShopId(draft.bill().id(), shopId).block()).isNull();
        assertThat(billRepository.findByIdAndShopId(draft.bill().id(), shopId).block().status())
                .isEqualTo(BillStatus.DRAFT);
    }

    @Test
    void returnRefundsOnlyPacksSoldAsPacksAndIsIdempotent() {
        TestStock stock = createStock(true, 10, 5, "2.00", LocalDate.now().plusYears(2));
        BillView draft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(stock.batch().id(), 2, 3))).block();
        BillView sale = billingService.confirm(
                shopId, draft.bill().id(), "staff-user", PaymentMethod.CARD).block();
        BillLine soldLine = sale.items().getFirst();
        Bill historicalSale = new Bill(sale.bill().id(), sale.bill().shopId(), sale.bill().billNumber(),
                sale.bill().status(), sale.bill().total(), sale.bill().createdBy(), sale.bill().createdAt(),
                sale.bill().confirmedBy(), Instant.now().minusSeconds(10L * 365 * 24 * 60 * 60),
                sale.bill().paymentMethod(), null, null, null);
        billRepository.save(historicalSale).block();
        BillReturnInput input = returnInput(UUID.randomUUID(), soldLine.id(), 1);

        BillReturnView returned = returnsService.returnPacks(
                shopId, historicalSale.id(), "staff-user", input).block();
        assertThat(returned.billReturn().reason()).isEqualTo("made-up return reason");
        assertThat(returned.billReturn().returnedBy()).isEqualTo("staff-user");
        assertThat(returned.billReturn().returnedAt()).isNotNull();
        assertThat(returned.billReturn().totalRefund()).isEqualByComparingTo("20.00");
        assertThat(returned.refund().amount()).isEqualByComparingTo("20.00");
        assertThat(returned.refund().paymentMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(37);

        BillReturnView replay = returnsService.returnPacks(
                shopId, sale.bill().id(), "staff-user", input).block();
        assertThat(replay.billReturn().id()).isEqualTo(returned.billReturn().id());
        assertThat(returnRepository.findAllByBillIdAndShopId(sale.bill().id(), shopId).count().block())
                .isEqualTo(1);
        assertThat(refundRepository.findAllByBillIdAndShopId(sale.bill().id(), shopId).count().block())
                .isEqualTo(1);
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(37);

        assertThatThrownBy(() -> returnsService.returnPacks(shopId, sale.bill().id(), "staff-user",
                returnInput(UUID.randomUUID(), soldLine.id(), 2)).block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("cannot exceed");
        assertThatThrownBy(() -> returnsService.cancel(shopId, sale.bill().id(), "owner", "mistake").block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("with returns");
    }

    @Test
    void looseUnitsCannotBeReturnedEvenWhenTheirCountEqualsAFullPack() {
        TestStock stock = createStock(true, 10, 3, "1.00", LocalDate.now().plusYears(1));
        BillView draft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(stock.batch().id(), 0, 10))).block();
        BillView sale = billingService.confirm(
                shopId, draft.bill().id(), "staff-user", PaymentMethod.CASH).block();

        assertThatThrownBy(() -> returnsService.returnPacks(shopId, sale.bill().id(), "staff-user",
                returnInput(UUID.randomUUID(), sale.items().getFirst().id(), 1)).block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("originally sold as packs");
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(20);
        assertThat(returnRepository.findAllByBillIdAndShopId(sale.bill().id(), shopId).count().block()).isZero();
    }

    @Test
    void billLinesWithoutRecordedSaleUnitsAreNotAssumedToBePackSales() {
        TestStock stock = createStock(false, 2, 3, "1.00", LocalDate.now().plusYears(1));
        BillView draft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(stock.batch().id(), 1, 0))).block();
        BillView sale = billingService.confirm(
                shopId, draft.bill().id(), "staff-user", PaymentMethod.CASH).block();
        BillLine current = sale.items().getFirst();
        BillLine legacy = new BillLine(current.id(), current.billId(), current.medicineId(),
                current.stockBatchId(), current.medicineName(), current.batchNumber(), current.packSize(),
                current.quantity(), 0, current.quantity(), false, current.unitPrice(), current.lineTotal());
        billLineRepository.save(legacy).block();

        assertThatThrownBy(() -> returnsService.returnPacks(shopId, sale.bill().id(), "staff-user",
                returnInput(UUID.randomUUID(), current.id(), 1)).block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("originally sold as packs");
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(4);
    }

    @Test
    void expiredItemsCannotBeReturned() {
        TestStock stock = createStock(false, 10, 3, "1.00", LocalDate.now().plusYears(1));
        BillView draft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(stock.batch().id(), 1, 0))).block();
        BillView sale = billingService.confirm(
                shopId, draft.bill().id(), "staff-user", PaymentMethod.CASH).block();
        batchRepository.save(stock.batch().withQuantityOnHand(20)).block();
        StockBatch batch = batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block();
        batchRepository.save(new StockBatch(batch.id(), batch.shopId(), batch.medicineId(), batch.purchaseLineId(),
                batch.batchNumber(), LocalDate.now().minusDays(1), batch.packSize(), batch.packsReceived(),
                batch.initialQuantity(), batch.quantityOnHand(), batch.purchasePricePerUnit(), batch.mrpPerUnit(),
                batch.receivedAt(), batch.receivedBy())).block();

        assertThatThrownBy(() -> returnsService.returnPacks(shopId, sale.bill().id(), "staff-user",
                returnInput(UUID.randomUUID(), sale.items().getFirst().id(), 1)).block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Expired items");
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(20);
        assertThat(refundRepository.findAllByBillIdAndShopId(sale.bill().id(), shopId).count().block()).isZero();
    }

    @Test
    void failedReturnRollsBackAllStockAndRefundChanges() {
        TestStock first = createStock(false, 2, 5, "1.00", LocalDate.now().plusYears(1));
        TestStock second = createStock(false, 2, 5, "1.00", LocalDate.now().plusYears(1), first.medicine());
        BillView draft = billingService.createDraft(shopId, "staff-user", billInput(
                new BillLineInput(first.batch().id(), 1, 0),
                new BillLineInput(second.batch().id(), 1, 0))).block();
        BillView sale = billingService.confirm(
                shopId, draft.bill().id(), "staff-user", PaymentMethod.CASH).block();
        StockBatch secondBatch = batchRepository.findByIdAndShopId(second.batch().id(), shopId).block();
        batchRepository.save(secondBatch.withQuantityOnHand(Integer.MAX_VALUE)).block();

        assertThatThrownBy(() -> returnsService.returnPacks(shopId, sale.bill().id(), "staff-user",
                new BillReturnInput(UUID.randomUUID(), "made-up reason", List.of(
                        new BillReturnLineInput(sale.items().get(0).id(), 1),
                        new BillReturnLineInput(sale.items().get(1).id(), 1)))).block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("stock limit");
        assertThat(batchRepository.findByIdAndShopId(first.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(8);
        assertThat(batchRepository.findByIdAndShopId(second.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(Integer.MAX_VALUE);
        assertThat(returnRepository.findAllByBillIdAndShopId(sale.bill().id(), shopId).count().block()).isZero();
        assertThat(refundRepository.findAllByBillIdAndShopId(sale.bill().id(), shopId).count().block()).isZero();
    }

    @Test
    void ownerCancellationRestoresStockAndRefundsFullPaidAmountInCashOnlyOnce() {
        TestStock stock = createStock(true, 10, 5, "1.25", LocalDate.now().plusYears(1));
        BillView draft = billingService.createDraft(shopId, "staff-user",
                billInput(new BillLineInput(stock.batch().id(), 2, 1))).block();
        BillView sale = billingService.confirm(
                shopId, draft.bill().id(), "staff-user", PaymentMethod.CARD).block();

        BillView cancelled = returnsService.cancel(shopId, sale.bill().id(), "owner-user", "entered by mistake")
                .block();
        assertThat(cancelled.bill().status()).isEqualTo(BillStatus.CANCELLED);
        assertThat(cancelled.bill().cancellationReason()).isEqualTo("entered by mistake");
        assertThat(cancelled.cancellationRefund().amount()).isEqualByComparingTo("26.25");
        assertThat(cancelled.cancellationRefund().paymentMethod()).isEqualTo(PaymentMethod.CASH);
        assertThat(paymentRepository.findByBillIdAndShopId(sale.bill().id(), shopId).block().amount())
                .isEqualByComparingTo("26.25");
        assertThat(batchRepository.findByIdAndShopId(stock.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(50);

        assertThatThrownBy(() -> returnsService.cancel(
                shopId, sale.bill().id(), "owner-user", "again").block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("Only a confirmed bill");
        assertThatThrownBy(() -> billingService.confirm(
                shopId, sale.bill().id(), "staff-user", PaymentMethod.CASH).block())
                .isInstanceOf(ResponseStatusException.class);
        assertThat(refundRepository.findAllByBillIdAndShopId(sale.bill().id(), shopId).count().block()).isEqualTo(1);
    }

    @Test
    void failedCancellationRollsBackStockBillStatusAndRefund() {
        TestStock first = createStock(false, 2, 5, "1.00", LocalDate.now().plusYears(1));
        TestStock second = createStock(false, 2, 5, "1.00", LocalDate.now().plusYears(1), first.medicine());
        BillView draft = billingService.createDraft(shopId, "staff-user", billInput(
                new BillLineInput(first.batch().id(), 1, 0),
                new BillLineInput(second.batch().id(), 1, 0))).block();
        BillView sale = billingService.confirm(
                shopId, draft.bill().id(), "staff-user", PaymentMethod.UPI).block();
        StockBatch secondBatch = batchRepository.findByIdAndShopId(second.batch().id(), shopId).block();
        batchRepository.save(secondBatch.withQuantityOnHand(Integer.MAX_VALUE)).block();

        assertThatThrownBy(() -> returnsService.cancel(
                shopId, sale.bill().id(), "owner-user", "entered by mistake").block())
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("stock limit");
        assertThat(batchRepository.findByIdAndShopId(first.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(8);
        assertThat(batchRepository.findByIdAndShopId(second.batch().id(), shopId).block().quantityOnHand())
                .isEqualTo(Integer.MAX_VALUE);
        assertThat(billRepository.findByIdAndShopId(sale.bill().id(), shopId).block().status())
                .isEqualTo(BillStatus.CONFIRMED);
        assertThat(refundRepository.findAllByBillIdAndShopId(sale.bill().id(), shopId).count().block()).isZero();
    }

    private TestStock createStock(
            boolean allowLoose,
            int packSize,
            int packs,
            String mrp,
            LocalDate expiry) {
        Medicine medicine = medicineService.create(shopId,
                new MedicineInput("Sample " + UUID.randomUUID(), "made-up ingredient",
                        "10 mg", "Tablet", allowLoose)).block();
        return createStock(allowLoose, packSize, packs, mrp, expiry, medicine);
    }

    private TestStock createStock(
            boolean allowLoose,
            int packSize,
            int packs,
            String mrp,
            LocalDate expiry,
            Medicine medicine) {
        String billNumber = "PUR-" + UUID.randomUUID();
        var purchase = purchaseService.create(shopId, "owner", new PurchaseInput(
                "Supplier " + UUID.randomUUID(), billNumber, LocalDate.now(),
                List.of(new PurchaseLineInput(medicine.id(), "LOT-" + UUID.randomUUID(), expiry,
                        packSize, packs, new BigDecimal("1.00"), new BigDecimal(mrp))))).block();
        purchaseService.confirm(shopId, purchase.purchase().id(), "owner").block();
        StockBatch batch = batchRepository.findAllByShopId(shopId)
                .filter(row -> row.purchaseLineId().equals(purchase.items().getFirst().id()))
                .blockFirst();
        return new TestStock(medicine, batch);
    }

    private static BillInput billInput(BillLineInput... lines) {
        return new BillInput(List.of(lines));
    }

    private static BillReturnInput returnInput(UUID idempotencyKey, UUID billLineId, int packQuantity) {
        return new BillReturnInput(idempotencyKey, "made-up return reason",
                List.of(new BillReturnLineInput(billLineId, packQuantity)));
    }

    private record TestStock(Medicine medicine, StockBatch batch) {
    }
}
