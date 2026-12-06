package com.chemistshop.data;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.HttpStatus;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
public class ShopDataBackupService {

    static final int FORMAT_VERSION = 1;
    static final int MAX_BACKUP_ROWS = 100_000;
    static final int MAX_BACKUP_BYTES = 20 * 1024 * 1024;
    static final int INSERT_BATCH_SIZE = 300;

    private static final Set<String> UUID_COLUMNS = Set.of(
            "id", "medicine_id", "purchase_id", "purchase_line_id", "stock_batch_id",
            "bill_id", "idempotency_key", "bill_line_id", "return_id");
    private static final Set<String> DATE_COLUMNS = Set.of("supplier_bill_date", "expiry_date");
    private static final Set<String> TIMESTAMP_COLUMNS = Set.of(
            "created_at", "updated_at", "confirmed_at", "received_at", "paid_at", "returned_at",
            "cancelled_at", "refunded_at", "adjusted_at");
    private static final Set<String> INTEGER_COLUMNS = Set.of(
            "minimum_stock_quantity", "pack_size", "packs", "units_received", "packs_received",
            "initial_quantity", "quantity_on_hand", "quantity", "pack_quantity", "loose_quantity",
            "previous_quantity", "new_quantity");
    private static final Set<String> DECIMAL_COLUMNS = Set.of(
            "purchase_price_per_unit", "mrp_per_unit", "total", "amount", "total_refund",
            "refund_amount", "unit_price", "line_total");
    private static final Set<String> BOOLEAN_COLUMNS = Set.of("allow_loose_sale", "sale_units_recorded");

    private static final List<TableSpec> EXPORT_ORDER = List.of(
            table("medicines",
                    "id, shop_id, brand_name, composition, strength, dosage_form, allow_loose_sale, "
                            + "minimum_stock_quantity, created_at, updated_at",
                    "SELECT * FROM medicines WHERE shop_id = :shopId"),
            table("purchases",
                    "id, shop_id, supplier_name, supplier_bill_number, supplier_bill_date, status, created_by, "
                            + "created_at, confirmed_by, confirmed_at",
                    "SELECT * FROM purchases WHERE shop_id = :shopId"),
            table("purchase_lines",
                    "id, purchase_id, medicine_id, batch_number, expiry_date, pack_size, packs, units_received, "
                            + "purchase_price_per_unit, mrp_per_unit",
                    "SELECT * FROM purchase_lines WHERE purchase_id IN "
                            + "(SELECT id FROM purchases WHERE shop_id = :shopId)"),
            table("stock_batches",
                    "id, shop_id, medicine_id, purchase_line_id, batch_number, expiry_date, pack_size, packs_received, "
                            + "initial_quantity, quantity_on_hand, purchase_price_per_unit, mrp_per_unit, received_at, received_by",
                    "SELECT * FROM stock_batches WHERE shop_id = :shopId"),
            table("bills",
                    "id, shop_id, bill_number, status, total, created_by, created_at, confirmed_by, confirmed_at, "
                            + "payment_method, cancelled_by, cancelled_at, cancellation_reason",
                    "SELECT * FROM bills WHERE shop_id = :shopId"),
            table("bill_lines",
                    "id, bill_id, medicine_id, stock_batch_id, medicine_name, batch_number, pack_size, quantity, "
                            + "unit_price, line_total, pack_quantity, loose_quantity, sale_units_recorded",
                    "SELECT * FROM bill_lines WHERE bill_id IN (SELECT id FROM bills WHERE shop_id = :shopId)"),
            table("payments",
                    "id, bill_id, amount, payment_method, paid_at, recorded_by",
                    "SELECT * FROM payments WHERE bill_id IN (SELECT id FROM bills WHERE shop_id = :shopId)"),
            table("shop_bill_sequences",
                    "shop_id, next_number",
                    "SELECT * FROM shop_bill_sequences WHERE shop_id = :shopId"),
            table("bill_returns",
                    "id, shop_id, bill_id, idempotency_key, reason, returned_by, returned_at, total_refund",
                    "SELECT * FROM bill_returns WHERE shop_id = :shopId"),
            table("bill_return_lines",
                    "id, return_id, bill_line_id, stock_batch_id, pack_quantity, quantity, refund_amount",
                    "SELECT * FROM bill_return_lines WHERE return_id IN "
                            + "(SELECT id FROM bill_returns WHERE shop_id = :shopId)"),
            table("bill_refunds",
                    "id, shop_id, bill_id, return_id, refund_type, amount, payment_method, refunded_at, recorded_by",
                    "SELECT * FROM bill_refunds WHERE shop_id = :shopId"),
            table("stock_adjustments",
                    "id, shop_id, stock_batch_id, previous_quantity, new_quantity, reason, adjusted_by, adjusted_at",
                    "SELECT * FROM stock_adjustments WHERE shop_id = :shopId"));

    private static final List<TableSpec> DELETE_ORDER = List.of(
            find("bill_return_lines"),
            find("bill_refunds"),
            find("bill_returns"),
            find("payments"),
            find("bill_lines"),
            find("bills"),
            find("stock_adjustments"),
            find("stock_batches"),
            find("purchase_lines"),
            find("purchases"),
            find("medicines"),
            find("shop_bill_sequences"));

    private final DatabaseClient databaseClient;
    private final ObjectMapper objectMapper;

    public ShopDataBackupService(DatabaseClient databaseClient, ObjectMapper objectMapper) {
        this.databaseClient = databaseClient;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public Mono<byte[]> createBackup(String shopId) {
        return Flux.fromIterable(EXPORT_ORDER)
                .concatMap(spec -> databaseClient.sql(spec.selectSql())
                        .bind("shopId", shopId)
                        .map((row, metadata) -> {
                            Map<String, String> values = new LinkedHashMap<>();
                            for (String column : spec.columns()) {
                                Object value = row.get(column);
                                values.put(column, value == null ? null : value.toString());
                            }
                            return values;
                        })
                        .all()
                        .collectList()
                        .map(rows -> Map.entry(spec.name(), rows)))
                .collectMap(Map.Entry::getKey, Map.Entry::getValue, LinkedHashMap::new)
                .map(tables -> new BackupDocument(FORMAT_VERSION, shopId, Instant.now(), tables))
                .flatMap(document -> Mono.fromCallable(() -> objectMapper.writeValueAsBytes(document))
                        .subscribeOn(Schedulers.parallel())
                        .map(bytes -> {
                            if (bytes.length > MAX_BACKUP_BYTES) {
                                throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                                        "Backup files are limited to 20 MB.");
                            }
                            return bytes;
                        })
                        .onErrorMap(JsonProcessingException.class,
                                error -> new IllegalStateException("Shop backup could not be encoded.", error)));
    }

    @Transactional
    public Mono<Void> restoreBackup(String shopId, BackupDocument document) {
        validateBackup(shopId, document);
        return Flux.fromIterable(DELETE_ORDER)
                .concatMap(spec -> databaseClient.sql(spec.deleteSql())
                        .bind("shopId", shopId)
                        .fetch()
                        .rowsUpdated())
                .thenMany(Flux.fromIterable(EXPORT_ORDER))
                .concatMap(spec -> insertTable(spec, document.tables().get(spec.name())))
                .then();
    }

    static void validateBackup(String shopId, BackupDocument document) {
        if (document == null || document.formatVersion() != FORMAT_VERSION
                || !shopId.equals(document.shopId()) || document.createdAt() == null
                || document.tables() == null || !document.tables().keySet().equals(
                        EXPORT_ORDER.stream().map(TableSpec::name).collect(java.util.stream.Collectors.toSet()))) {
            throw invalidBackup("Backup version, shop, creation time, or table list is invalid.");
        }

        if (document.tables().values().stream().anyMatch(java.util.Objects::isNull)) {
            throw invalidBackup("Backup table data is missing.");
        }
        int totalRows = document.tables().values().stream().mapToInt(List::size).sum();
        if (totalRows > MAX_BACKUP_ROWS) {
            throw invalidBackup("Backup contains too many rows.");
        }
        for (TableSpec spec : EXPORT_ORDER) {
            for (Map<String, String> row : document.tables().get(spec.name())) {
                if (row == null || !row.keySet().equals(new HashSet<>(spec.columns()))) {
                    throw invalidBackup("Backup table " + spec.name() + " has an invalid row shape.");
                }
                for (String value : row.values()) {
                    if (value != null && (value.length() > 1_000_000 || value.indexOf('\0') >= 0)) {
                        throw invalidBackup("Backup contains an invalid field value.");
                    }
                }
                for (String column : spec.columns()) {
                    String value = row.get(column);
                    if (value != null) {
                        try {
                            typedValue(column, value);
                        } catch (IllegalArgumentException | DateTimeException error) {
                            throw invalidBackup("Backup contains an invalid " + column + " value.");
                        }
                    }
                }
                if (spec.hasShopId() && !shopId.equals(row.get("shop_id"))) {
                    throw invalidBackup("Backup contains records outside the signed-in shop.");
                }
            }
        }
        validateReferences(document.tables());
    }

    private Mono<Long> insertTable(TableSpec spec, List<Map<String, String>> rows) {
        List<List<Map<String, String>>> chunks = new ArrayList<>();
        for (int start = 0; start < rows.size(); start += INSERT_BATCH_SIZE) {
            chunks.add(rows.subList(start, Math.min(start + INSERT_BATCH_SIZE, rows.size())));
        }
        return Flux.fromIterable(chunks)
                .concatMap(chunk -> {
                    DatabaseClient.GenericExecuteSpec statement = databaseClient.sql(insertSql(spec, chunk));
                    int parameterIndex = 0;
                    for (Map<String, String> row : chunk) {
                        for (String column : spec.columns()) {
                            String parameter = "v" + parameterIndex++;
                            String value = row.get(column);
                            Class<?> type = columnType(column);
                            statement = value == null
                                    ? statement.bindNull(parameter, type)
                                    : statement.bind(parameter, typedValue(column, value));
                        }
                    }
                    return statement.fetch().rowsUpdated();
                })
                .reduce(0L, Long::sum)
                .defaultIfEmpty(0L);
    }

    private static String insertSql(TableSpec spec, List<Map<String, String>> rows) {
        StringBuilder sql = new StringBuilder("INSERT INTO ")
                .append(spec.name())
                .append(" (")
                .append(String.join(", ", spec.columns()))
                .append(") VALUES ");
        int parameterIndex = 0;
        for (int rowIndex = 0; rowIndex < rows.size(); rowIndex++) {
            if (rowIndex > 0) {
                sql.append(", ");
            }
            sql.append('(');
            for (int columnIndex = 0; columnIndex < spec.columns().size(); columnIndex++) {
                if (columnIndex > 0) {
                    sql.append(", ");
                }
                sql.append(":v").append(parameterIndex++);
            }
            sql.append(')');
        }
        return sql.toString();
    }

    private static Object typedValue(String column, String value) {
        if (UUID_COLUMNS.contains(column)) {
            return java.util.UUID.fromString(value);
        }
        if (DATE_COLUMNS.contains(column)) {
            return LocalDate.parse(value);
        }
        if (TIMESTAMP_COLUMNS.contains(column)) {
            return OffsetDateTime.parse(value);
        }
        if (INTEGER_COLUMNS.contains(column)) {
            return Integer.valueOf(value);
        }
        if ("next_number".equals(column)) {
            return Long.valueOf(value);
        }
        if (DECIMAL_COLUMNS.contains(column)) {
            return new BigDecimal(value);
        }
        if (BOOLEAN_COLUMNS.contains(column)) {
            if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                throw new IllegalArgumentException("Invalid boolean.");
            }
            return Boolean.valueOf(value);
        }
        return value;
    }

    private static Class<?> columnType(String column) {
        if (UUID_COLUMNS.contains(column)) {
            return java.util.UUID.class;
        }
        if (DATE_COLUMNS.contains(column)) {
            return LocalDate.class;
        }
        if (TIMESTAMP_COLUMNS.contains(column)) {
            return OffsetDateTime.class;
        }
        if (INTEGER_COLUMNS.contains(column)) {
            return Integer.class;
        }
        if ("next_number".equals(column)) {
            return Long.class;
        }
        if (DECIMAL_COLUMNS.contains(column)) {
            return BigDecimal.class;
        }
        if (BOOLEAN_COLUMNS.contains(column)) {
            return Boolean.class;
        }
        return String.class;
    }

    private static void validateReferences(Map<String, List<Map<String, String>>> tables) {
        Set<String> medicines = ids(tables, "medicines", "id");
        Set<String> purchases = ids(tables, "purchases", "id");
        Set<String> purchaseLines = ids(tables, "purchase_lines", "id");
        Set<String> batches = ids(tables, "stock_batches", "id");
        Set<String> bills = ids(tables, "bills", "id");
        Set<String> billLines = ids(tables, "bill_lines", "id");
        Set<String> returns = ids(tables, "bill_returns", "id");
        ids(tables, "payments", "id");
        ids(tables, "bill_return_lines", "id");
        ids(tables, "bill_refunds", "id");
        ids(tables, "stock_adjustments", "id");
        if (tables.get("shop_bill_sequences").size() > 1) {
            throw invalidBackup("Backup contains duplicate shop bill sequences.");
        }

        requireReferences(tables, "purchase_lines", "purchase_id", purchases);
        requireReferences(tables, "purchase_lines", "medicine_id", medicines);
        requireReferences(tables, "stock_batches", "medicine_id", medicines);
        requireReferences(tables, "stock_batches", "purchase_line_id", purchaseLines);
        requireReferences(tables, "bill_lines", "bill_id", bills);
        requireReferences(tables, "bill_lines", "medicine_id", medicines);
        requireReferences(tables, "bill_lines", "stock_batch_id", batches);
        requireReferences(tables, "payments", "bill_id", bills);
        requireReferences(tables, "bill_returns", "bill_id", bills);
        requireReferences(tables, "bill_return_lines", "return_id", returns);
        requireReferences(tables, "bill_return_lines", "bill_line_id", billLines);
        requireReferences(tables, "bill_return_lines", "stock_batch_id", batches);
        requireReferences(tables, "bill_refunds", "bill_id", bills);
        requireReferences(tables, "bill_refunds", "return_id", returns, true);
        requireReferences(tables, "stock_adjustments", "stock_batch_id", batches);
    }

    private static Set<String> ids(Map<String, List<Map<String, String>>> tables, String table, String column) {
        Set<String> result = new HashSet<>();
        for (Map<String, String> row : tables.get(table)) {
            String id = row.get(column);
            if (id == null || !result.add(id)) {
                throw invalidBackup("Backup contains a missing or duplicate identifier in " + table + ".");
            }
        }
        return result;
    }

    private static void requireReferences(
            Map<String, List<Map<String, String>>> tables,
            String table,
            String column,
            Set<String> validIds) {
        requireReferences(tables, table, column, validIds, false);
    }

    private static void requireReferences(
            Map<String, List<Map<String, String>>> tables,
            String table,
            String column,
            Set<String> validIds,
            boolean nullable) {
        for (Map<String, String> row : tables.get(table)) {
            String reference = row.get(column);
            if ((reference == null && !nullable) || (reference != null && !validIds.contains(reference))) {
                throw invalidBackup("Backup contains an invalid " + column + " reference in " + table + ".");
            }
        }
    }

    private static TableSpec table(String name, String columns, String selectSql) {
        return new TableSpec(name, Arrays.asList(columns.split(", ")), selectSql, deleteSql(name));
    }

    private static TableSpec find(String name) {
        return EXPORT_ORDER.stream().filter(spec -> spec.name().equals(name)).findFirst().orElseThrow();
    }

    private static String deleteSql(String table) {
        return switch (table) {
            case "bill_return_lines" -> "DELETE FROM bill_return_lines WHERE return_id IN "
                    + "(SELECT id FROM bill_returns WHERE shop_id = :shopId)";
            case "payments" -> "DELETE FROM payments WHERE bill_id IN "
                    + "(SELECT id FROM bills WHERE shop_id = :shopId)";
            case "bill_lines" -> "DELETE FROM bill_lines WHERE bill_id IN "
                    + "(SELECT id FROM bills WHERE shop_id = :shopId)";
            case "purchase_lines" -> "DELETE FROM purchase_lines WHERE purchase_id IN "
                    + "(SELECT id FROM purchases WHERE shop_id = :shopId)";
            default -> "DELETE FROM " + table + " WHERE shop_id = :shopId";
        };
    }

    private static ResponseStatusException invalidBackup(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
    }

    private record TableSpec(String name, List<String> columns, String selectSql, String deleteSql) {
        boolean hasShopId() {
            return columns.contains("shop_id");
        }
    }
}
