package com.chemistshop.data;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.chemistshop.medicines.MedicineRepository;
import com.chemistshop.purchases.PurchaseRepository;
import com.chemistshop.purchases.StockBatch;
import com.chemistshop.purchases.StockBatchRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.r2dbc.core.DatabaseClient;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DATA_DB_INTEGRATION", matches = "true")
class ShopDataIntegrationTest {

    private static final List<String> TABLE_NAMES = List.of(
            "medicines", "purchases", "purchase_lines", "stock_batches", "bills", "bill_lines",
            "payments", "shop_bill_sequences", "bill_returns", "bill_return_lines", "bill_refunds",
            "stock_adjustments");

    @Autowired
    private CsvImportService importService;

    @Autowired
    private ShopDataBackupService backupService;

    @Autowired
    private MedicineRepository medicineRepository;

    @Autowired
    private PurchaseRepository purchaseRepository;

    @Autowired
    private StockBatchRepository batchRepository;

    @Autowired
    private DatabaseClient databaseClient;

    @Autowired
    private ObjectMapper objectMapper;

    private final String shopId = "data-integration-" + UUID.randomUUID();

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
        dropRollbackTrigger();
        backupService.restoreBackup(shopId, emptyBackup()).block();
    }

    @Test
    void importsBatchesAndRestoresACompleteShopBackup() throws Exception {
        ImportResult result = importService.importCsv(shopId, "owner", csv(
                row("INV-1", "LOT-1", "5"),
                row("INV-1", "LOT-2", "2"))).block();

        assertThat(result.imported()).isTrue();
        assertThat(medicineRepository.search(shopId, "").count().block()).isEqualTo(1);
        assertThat(purchaseRepository.findAllByShopId(shopId).count().block()).isEqualTo(1);
        assertThat(batchRepository.findAllByShopId(shopId).count().block()).isEqualTo(2);
        seedBillingAndHistory(batchRepository.findAllByShopId(shopId).collectList().block().getFirst());

        byte[] backupBytes = backupService.createBackup(shopId).block();
        BackupDocument backup = objectMapper.readValue(backupBytes, BackupDocument.class);
        assertThat(backup.tables().get("bills")).hasSize(1);
        assertThat(backup.tables().get("bill_lines")).hasSize(1);
        assertThat(backup.tables().get("payments")).hasSize(1);
        assertThat(backup.tables().get("bill_returns")).hasSize(1);
        assertThat(backup.tables().get("bill_return_lines")).hasSize(1);
        assertThat(backup.tables().get("bill_refunds")).hasSize(1);
        assertThat(backup.tables().get("stock_adjustments")).hasSize(1);
        databaseClient.sql("UPDATE stock_batches SET quantity_on_hand = 0 WHERE shop_id = :shopId")
                .bind("shopId", shopId)
                .fetch()
                .rowsUpdated()
                .block();

        backupService.restoreBackup(shopId, backup).block();

        assertThat(medicineRepository.search(shopId, "").count().block()).isEqualTo(1);
        assertThat(purchaseRepository.findAllByShopId(shopId).count().block()).isEqualTo(1);
        assertThat(batchRepository.findAllByShopId(shopId).map(batch -> batch.quantityOnHand())
                .collectList().block()).containsExactlyInAnyOrder(50, 20);
        BackupDocument restored = objectMapper.readValue(backupService.createBackup(shopId).block(),
                BackupDocument.class);
        assertThat(restored.tables().get("bill_returns")).hasSize(1);
        assertThat(restored.tables().get("bill_return_lines")).hasSize(1);
        assertThat(restored.tables().get("bill_refunds")).hasSize(1);
        assertThat(restored.tables().get("stock_adjustments")).hasSize(1);
        assertThat(restored.tables().get("stock_adjustments").getFirst().get("reason"))
                .isEqualTo("O'Brien; DROP TABLE medicines");
    }

    @Test
    void rollsBackTheWholeCsvImportWhenALaterPurchaseFails() {
        installRollbackTrigger();
        byte[] csv = csv(row("INV-GOOD", "LOT-1", "5"), row("INV-FAIL", "LOT-2", "2"));

        assertThatThrownBy(() -> importService.importCsv(shopId, "owner", csv).block())
                .isInstanceOf(RuntimeException.class);

        assertThat(medicineRepository.search(shopId, "").count().block()).isZero();
        assertThat(purchaseRepository.findAllByShopId(shopId).count().block()).isZero();
        assertThat(batchRepository.findAllByShopId(shopId).count().block()).isZero();
    }

    @Test
    void failedRestoreLeavesTheCurrentShopDataIntact() throws Exception {
        importService.importCsv(shopId, "owner", csv(row("INV-1", "LOT-1", "5"))).block();
        BackupDocument backup = objectMapper.readValue(backupService.createBackup(shopId).block(),
                BackupDocument.class);
        installRestoreFailureTrigger();

        assertThatThrownBy(() -> backupService.restoreBackup(shopId, backup).block())
                .isInstanceOf(RuntimeException.class);

        assertThat(medicineRepository.search(shopId, "").count().block()).isEqualTo(1);
        assertThat(purchaseRepository.findAllByShopId(shopId).count().block()).isEqualTo(1);
        assertThat(batchRepository.findAllByShopId(shopId).map(batch -> batch.quantityOnHand())
                .collectList().block()).containsExactly(50);
    }

    private void installRollbackTrigger() {
        databaseClient.sql("""
                CREATE FUNCTION data_import_rollback_test() RETURNS trigger
                LANGUAGE plpgsql AS $$
                BEGIN
                    IF NEW.supplier_bill_number = 'INV-FAIL' THEN
                        RAISE EXCEPTION 'intentional import rollback test';
                    END IF;
                    RETURN NEW;
                END;
                $$
                """).fetch().rowsUpdated().block();
        databaseClient.sql("""
                CREATE TRIGGER data_import_rollback_test
                BEFORE INSERT ON purchases
                FOR EACH ROW EXECUTE FUNCTION data_import_rollback_test()
                """).fetch().rowsUpdated().block();
    }

    private void installRestoreFailureTrigger() {
        databaseClient.sql("""
                CREATE FUNCTION data_backup_restore_test() RETURNS trigger
                LANGUAGE plpgsql AS $$
                BEGIN
                    RAISE EXCEPTION 'intentional backup restore rollback test';
                END;
                $$
                """).fetch().rowsUpdated().block();
        databaseClient.sql("""
                CREATE TRIGGER data_backup_restore_test
                BEFORE INSERT ON stock_batches
                FOR EACH ROW EXECUTE FUNCTION data_backup_restore_test()
                """).fetch().rowsUpdated().block();
    }

    private void dropRollbackTrigger() {
        databaseClient.sql("DROP TRIGGER IF EXISTS data_import_rollback_test ON purchases")
                .fetch().rowsUpdated().block();
        databaseClient.sql("DROP FUNCTION IF EXISTS data_import_rollback_test()")
                .fetch().rowsUpdated().block();
        databaseClient.sql("DROP TRIGGER IF EXISTS data_backup_restore_test ON stock_batches")
                .fetch().rowsUpdated().block();
        databaseClient.sql("DROP FUNCTION IF EXISTS data_backup_restore_test()")
                .fetch().rowsUpdated().block();
    }

    private void seedBillingAndHistory(StockBatch batch) {
        UUID billId = UUID.randomUUID();
        UUID billLineId = UUID.randomUUID();
        UUID returnId = UUID.randomUUID();
        UUID returnLineId = UUID.randomUUID();
        UUID refundId = UUID.randomUUID();
        Instant now = Instant.parse("2026-03-16T00:00:00Z");

        databaseClient.sql("""
                INSERT INTO bills (id, shop_id, bill_number, status, total, created_by, created_at,
                    confirmed_by, confirmed_at, payment_method)
                VALUES (:id, :shopId, 'BILL-DATA-1', 'CONFIRMED', 30.00, 'owner', :now,
                    'owner', :now, 'CASH')
                """)
                .bind("id", billId)
                .bind("shopId", shopId)
                .bind("now", now)
                .fetch().rowsUpdated().block();
        databaseClient.sql("""
                INSERT INTO bill_lines (id, bill_id, medicine_id, stock_batch_id, medicine_name,
                    batch_number, pack_size, quantity, unit_price, line_total, pack_quantity,
                    loose_quantity, sale_units_recorded)
                VALUES (:id, :billId, :medicineId, :batchId, 'Sample', :batchNumber, 10, 10,
                    3.00, 30.00, 1, 0, TRUE)
                """)
                .bind("id", billLineId)
                .bind("billId", billId)
                .bind("medicineId", batch.medicineId())
                .bind("batchId", batch.id())
                .bind("batchNumber", batch.batchNumber())
                .fetch().rowsUpdated().block();
        databaseClient.sql("""
                INSERT INTO payments (id, bill_id, amount, payment_method, paid_at, recorded_by)
                VALUES (:id, :billId, 30.00, 'CASH', :now, 'owner')
                """)
                .bind("id", UUID.randomUUID())
                .bind("billId", billId)
                .bind("now", now)
                .fetch().rowsUpdated().block();
        databaseClient.sql("""
                INSERT INTO shop_bill_sequences (shop_id, next_number) VALUES (:shopId, 2)
                """)
                .bind("shopId", shopId)
                .fetch().rowsUpdated().block();
        databaseClient.sql("""
                INSERT INTO bill_returns (id, shop_id, bill_id, idempotency_key, reason, returned_by,
                    returned_at, total_refund)
                VALUES (:id, :shopId, :billId, :key, 'Made-up return', 'owner', :now, 30.00)
                """)
                .bind("id", returnId)
                .bind("shopId", shopId)
                .bind("billId", billId)
                .bind("key", UUID.randomUUID())
                .bind("now", now)
                .fetch().rowsUpdated().block();
        databaseClient.sql("""
                INSERT INTO bill_return_lines (id, return_id, bill_line_id, stock_batch_id,
                    pack_quantity, quantity, refund_amount)
                VALUES (:id, :returnId, :billLineId, :batchId, 1, 10, 30.00)
                """)
                .bind("id", returnLineId)
                .bind("returnId", returnId)
                .bind("billLineId", billLineId)
                .bind("batchId", batch.id())
                .fetch().rowsUpdated().block();
        databaseClient.sql("""
                INSERT INTO bill_refunds (id, shop_id, bill_id, return_id, refund_type, amount,
                    payment_method, refunded_at, recorded_by)
                VALUES (:id, :shopId, :billId, :returnId, 'RETURN', 30.00, 'CASH', :now, 'owner')
                """)
                .bind("id", refundId)
                .bind("shopId", shopId)
                .bind("billId", billId)
                .bind("returnId", returnId)
                .bind("now", now)
                .fetch().rowsUpdated().block();
        databaseClient.sql("""
                INSERT INTO stock_adjustments (id, shop_id, stock_batch_id, previous_quantity,
                    new_quantity, reason, adjusted_by, adjusted_at)
                VALUES (:id, :shopId, :batchId, 45, 50, :reason, 'owner', :now)
                """)
                .bind("id", UUID.randomUUID())
                .bind("shopId", shopId)
                .bind("batchId", batch.id())
                .bind("reason", "O'Brien; DROP TABLE medicines")
                .bind("now", now)
                .fetch().rowsUpdated().block();
    }

    private byte[] csv(String... rows) {
        String header = String.join(",", CsvImportParser.HEADERS);
        return (header + "\n" + String.join("\n", rows) + "\n").getBytes(StandardCharsets.UTF_8);
    }

    private static String row(String billNumber, String batchNumber, String packs) {
        return "Sample,ingredient,10 mg,Tablet,Supplier A," + billNumber + ",2026-03-16,"
                + batchNumber + ",2028-03-16,10," + packs + ",2.50,3.00";
    }

    private BackupDocument emptyBackup() {
        Map<String, List<Map<String, String>>> tables = new LinkedHashMap<>();
        TABLE_NAMES.forEach(table -> tables.put(table, new ArrayList<>()));
        return new BackupDocument(1, shopId, Instant.now(), tables);
    }
}
