package com.chemistshop.reports;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
public class ShopReportsService {

    private final DatabaseClient databaseClient;
    private final ZoneId timeZone;

    public ShopReportsService(
            DatabaseClient databaseClient,
            @Value("${chemist-shop.backup.time-zone:Asia/Kolkata}") String timeZone) {
        this.databaseClient = databaseClient;
        this.timeZone = ZoneId.of(timeZone);
    }

    public Mono<SalesSummary> dailySummary(String shopId, LocalDate date) {
        return summary(shopId, date, date.plusDays(1))
                .map(result -> new SalesSummary(date, result.billCount(), result.grossSales(),
                        result.refunds(), result.netSales()));
    }

    public Flux<SalesByItem> salesByItem(String shopId, LocalDate date) {
        TimeRange range = range(date, date.plusDays(1));
        return databaseClient.sql("""
                        SELECT bl.medicine_name,
                               COALESCE(SUM(bl.quantity), 0)::BIGINT AS units_sold,
                               COALESCE(SUM(bl.line_total), 0) AS gross_sales
                        FROM bill_lines bl
                        JOIN bills b ON b.id = bl.bill_id
                        WHERE b.shop_id = :shopId
                          AND b.status IN ('CONFIRMED', 'CANCELLED')
                          AND b.confirmed_at >= :start AND b.confirmed_at < :end
                        GROUP BY bl.medicine_name
                        ORDER BY bl.medicine_name
                        """)
                .bind("shopId", shopId)
                .bind("start", range.start())
                .bind("end", range.end())
                .map((row, metadata) -> new SalesByItem(
                        date,
                        row.get("medicine_name", String.class),
                        Objects.requireNonNull(row.get("units_sold", Long.class)),
                        Objects.requireNonNull(row.get("gross_sales", BigDecimal.class))))
                .all();
    }

    public Flux<LowStockItem> lowStock(String shopId) {
        LocalDate asOfDate = LocalDate.now(timeZone);
        return databaseClient.sql("""
                        SELECT m.id, m.brand_name, m.strength, m.minimum_stock_quantity,
                               COALESCE(SUM(CASE WHEN sb.expiry_date >= :asOfDate
                                                 THEN sb.quantity_on_hand ELSE 0 END), 0)::BIGINT AS available_units
                        FROM medicines m
                        LEFT JOIN stock_batches sb
                          ON sb.medicine_id = m.id AND sb.shop_id = m.shop_id
                        WHERE m.shop_id = :shopId
                        GROUP BY m.id, m.brand_name, m.strength, m.minimum_stock_quantity
                        HAVING COALESCE(SUM(CASE WHEN sb.expiry_date >= :asOfDate
                                                 THEN sb.quantity_on_hand ELSE 0 END), 0)
                               <= m.minimum_stock_quantity
                        ORDER BY m.brand_name, m.strength
                        """)
                .bind("shopId", shopId)
                .bind("asOfDate", asOfDate)
                .map((row, metadata) -> new LowStockItem(
                        row.get("brand_name", String.class),
                        row.get("strength", String.class),
                        Objects.requireNonNull(row.get("available_units", Long.class)),
                        Objects.requireNonNull(row.get("minimum_stock_quantity", Integer.class))))
                .all();
    }

    public Flux<ReturnedItem> returns(String shopId, LocalDate date) {
        TimeRange range = range(date, date.plusDays(1));
        return databaseClient.sql("""
                        SELECT br.returned_at, b.bill_number, bl.medicine_name,
                               brl.quantity, brl.refund_amount, br.reason, br.returned_by
                        FROM bill_returns br
                        JOIN bills b ON b.id = br.bill_id
                        JOIN bill_return_lines brl ON brl.return_id = br.id
                        JOIN bill_lines bl ON bl.id = brl.bill_line_id
                        WHERE br.shop_id = :shopId
                          AND br.returned_at >= :start AND br.returned_at < :end
                        ORDER BY br.returned_at, b.bill_number, bl.medicine_name
                        """)
                .bind("shopId", shopId)
                .bind("start", range.start())
                .bind("end", range.end())
                .map((row, metadata) -> new ReturnedItem(
                        row.get("returned_at", OffsetDateTime.class),
                        row.get("bill_number", String.class),
                        row.get("medicine_name", String.class),
                        Objects.requireNonNull(row.get("quantity", Integer.class)),
                        Objects.requireNonNull(row.get("refund_amount", BigDecimal.class)),
                        row.get("reason", String.class),
                        row.get("returned_by", String.class)))
                .all();
    }

    public Mono<SalesSummary> monthlyTotals(String shopId, int year, int month) {
        LocalDate start = LocalDate.of(year, month, 1);
        LocalDate end = start.plusMonths(1);
        return summary(shopId, start, end)
                .map(result -> new SalesSummary(start, result.billCount(), result.grossSales(),
                        result.refunds(), result.netSales()));
    }

    private Mono<SalesSummaryValues> summary(String shopId, LocalDate from, LocalDate until) {
        TimeRange range = range(from, until);
        return databaseClient.sql("""
                        SELECT COUNT(p.id)::BIGINT AS bill_count,
                               COALESCE(SUM(p.amount), 0) AS gross_sales,
                               (SELECT COALESCE(SUM(r.amount), 0)
                                FROM bill_refunds r
                                WHERE r.shop_id = :shopId
                                  AND r.refunded_at >= :start AND r.refunded_at < :end) AS refunds
                        FROM payments p
                        JOIN bills b ON b.id = p.bill_id
                        WHERE b.shop_id = :shopId
                          AND p.paid_at >= :start AND p.paid_at < :end
                        """)
                .bind("shopId", shopId)
                .bind("start", range.start())
                .bind("end", range.end())
                .map((row, metadata) -> {
                    BigDecimal gross = Objects.requireNonNull(row.get("gross_sales", BigDecimal.class));
                    BigDecimal refunds = Objects.requireNonNull(row.get("refunds", BigDecimal.class));
                    return new SalesSummaryValues(
                            Objects.requireNonNull(row.get("bill_count", Long.class)),
                            gross,
                            refunds,
                            gross.subtract(refunds));
                })
                .one();
    }

    private TimeRange range(LocalDate from, LocalDate until) {
        return new TimeRange(from.atStartOfDay(timeZone).toOffsetDateTime(),
                until.atStartOfDay(timeZone).toOffsetDateTime());
    }

    private record TimeRange(OffsetDateTime start, OffsetDateTime end) {
    }

    private record SalesSummaryValues(long billCount, BigDecimal grossSales, BigDecimal refunds, BigDecimal netSales) {
    }

    public record SalesSummary(LocalDate date, long billCount, BigDecimal grossSales,
                               BigDecimal refunds, BigDecimal netSales) {
    }

    public record SalesByItem(LocalDate date, String medicineName, long unitsSold, BigDecimal grossSales) {
    }

    public record LowStockItem(String medicineName, String strength, long availableUnits, int minimumStockQuantity) {
    }

    public record ReturnedItem(OffsetDateTime returnedAt, String billNumber, String medicineName, int quantity,
                               BigDecimal refundAmount, String reason, String returnedBy) {
    }
}
