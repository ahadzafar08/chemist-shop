package com.chemistshop.data;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import com.chemistshop.medicines.Medicine;
import com.chemistshop.medicines.MedicineInput;
import com.chemistshop.medicines.MedicineRepository;
import com.chemistshop.medicines.MedicineService;
import com.chemistshop.purchases.PurchaseInput;
import com.chemistshop.purchases.PurchaseLineInput;
import com.chemistshop.purchases.PurchaseRepository;
import com.chemistshop.purchases.PurchaseService;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Service
public class CsvImportService {

    static final int MAX_FILE_BYTES = 20 * 1024 * 1024;
    private static final BigDecimal MAX_PRICE = new BigDecimal("9999999999.99");

    private final CsvImportParser parser = new CsvImportParser();
    private final MedicineRepository medicineRepository;
    private final PurchaseRepository purchaseRepository;
    private final MedicineService medicineService;
    private final PurchaseService purchaseService;

    public CsvImportService(
            MedicineRepository medicineRepository,
            PurchaseRepository purchaseRepository,
            MedicineService medicineService,
            PurchaseService purchaseService) {
        this.medicineRepository = medicineRepository;
        this.purchaseRepository = purchaseRepository;
        this.medicineService = medicineService;
        this.purchaseService = purchaseService;
    }

    @Transactional
    public Mono<ImportResult> importCsv(String shopId, String username, byte[] content) {
        if (content.length > MAX_FILE_BYTES) {
            return Mono.error(new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "CSV files must be 20 MB or smaller."));
        }
        return Mono.fromCallable(() -> {
                    try {
                        String csv = decodeUtf8(content);
                        CsvImportParser.ParseResult parsed = parser.parse(csv);
                        if (!parsed.problems().isEmpty()) {
                            return new Validation(List.of(), parsed.problems());
                        }
                        return validateRows(parsed.rows());
                    } catch (CharacterCodingException error) {
                        return new Validation(List.of(),
                                List.of(new ImportProblem(1, "The CSV file must use UTF-8 encoding.")));
                    }
                })
                .subscribeOn(Schedulers.parallel())
                .flatMap(validation -> {
                    if (!validation.problems().isEmpty()) {
                        return Mono.just(failure(validation.problems()));
                    }
                    return validateExistingData(shopId, validation.rows())
                            .flatMap(problems -> {
                                if (!problems.isEmpty()) {
                                    return Mono.just(failure(problems));
                                }
                                return saveImport(shopId, username, validation.rows());
                            });
                });
    }

    private Mono<List<ImportProblem>> validateExistingData(String shopId, List<ValidatedRow> rows) {
        List<MedicineKey> medicineKeys = rows.stream().map(ValidatedRow::medicineKey).distinct().toList();
        List<InvoiceKey> invoices = rows.stream().map(ValidatedRow::invoiceKey).distinct().toList();

        Mono<List<ImportProblem>> medicineProblems = Flux.fromIterable(medicineKeys)
                .concatMap(key -> medicineRepository.findExactMatch(shopId, key.brandName(), key.composition(),
                                key.strength(), key.dosageForm())
                        .collectList()
                        .flatMapMany(matches -> matches.size() > 1
                                ? Flux.fromIterable(rows.stream()
                                        .filter(row -> row.medicineKey().equals(key))
                                        .map(row -> new ImportProblem(row.rowNumber(),
                                                "More than one existing medicine exactly matches this row; "
                                                        + "resolve the duplicate medicines first."))
                                        .toList())
                                : Flux.empty()))
                .collectList();

        Mono<List<ImportProblem>> invoiceProblems = Flux.fromIterable(invoices)
                .concatMap(key -> purchaseRepository.hasSupplierBill(shopId, key.supplierName(), key.billNumber())
                        .flatMapMany(duplicate -> duplicate
                                ? Flux.fromIterable(rows.stream()
                                        .filter(row -> row.invoiceKey().equals(key))
                                        .map(row -> new ImportProblem(row.rowNumber(),
                                                "This supplier bill is already recorded; remove it from the CSV "
                                                        + "or use a new bill number."))
                                        .toList())
                                : Flux.empty()))
                .collectList();

        return Mono.zip(medicineProblems, invoiceProblems)
                .map(results -> {
                    List<ImportProblem> problems = new ArrayList<>(results.getT1());
                    problems.addAll(results.getT2());
                    return problems.stream().sorted(Comparator.comparingInt(ImportProblem::row)).toList();
                });
    }

    private Mono<ImportResult> saveImport(String shopId, String username, List<ValidatedRow> rows) {
        Map<MedicineKey, Medicine> resolved = new LinkedHashMap<>();
        List<MedicineKey> medicineKeys = rows.stream().map(ValidatedRow::medicineKey).distinct().toList();
        return Flux.fromIterable(medicineKeys)
                .concatMap(key -> medicineRepository.findExactMatch(shopId, key.brandName(), key.composition(),
                                key.strength(), key.dosageForm())
                        .collectList()
                        .flatMap(matches -> matches.isEmpty()
                                ? createMedicine(shopId, key, rows)
                                        .map(medicine -> Map.entry(key, medicine))
                                : matches.size() == 1
                                        ? Mono.just(Map.entry(key, matches.getFirst()))
                                        : Mono.error(new ResponseStatusException(HttpStatus.CONFLICT,
                                                "More than one existing medicine exactly matches this row."))))
                .doOnNext(entry -> resolved.put(entry.getKey(), entry.getValue()))
                .thenMany(Flux.fromIterable(groupRowsByInvoice(rows).entrySet()))
                .concatMap(entry -> {
                    List<ValidatedRow> invoiceRows = entry.getValue();
                    ValidatedRow first = invoiceRows.getFirst();
                    PurchaseInput input = new PurchaseInput(
                            first.supplierName(),
                            first.supplierBillNumber(),
                            first.supplierBillDate(),
                            invoiceRows.stream()
                                    .map(row -> new PurchaseLineInput(
                                            resolved.get(row.medicineKey()).id(),
                                            row.batchNumber(),
                                            row.expiryDate(),
                                            row.packSize(),
                                            row.packs(),
                                            row.purchasePricePerUnit(),
                                            row.mrpPerUnit()))
                                    .toList());
                    return purchaseService.create(shopId, username, input)
                            .flatMap(purchase -> purchaseService.confirm(
                                    shopId, purchase.purchase().id(), username));
                })
                .collectList()
                .map(imported -> new ImportResult(
                        true,
                        (int) rows.stream().map(ValidatedRow::medicineKey).distinct().count(),
                        rows.size(),
                        List.of()));
    }

    private Mono<Medicine> createMedicine(String shopId, MedicineKey key, List<ValidatedRow> rows) {
        ValidatedRow source = rows.stream()
                .filter(row -> row.medicineKey().equals(key))
                .findFirst()
                .orElseThrow();
        return medicineService.create(shopId, new MedicineInput(
                source.brandName(), source.composition(), source.strength(), source.dosageForm(), false));
    }

    private static Validation validateRows(List<CsvImportParser.CsvRow> sourceRows) {
        List<ValidatedRow> rows = new ArrayList<>();
        List<ImportProblem> problems = new ArrayList<>();
        for (CsvImportParser.CsvRow source : sourceRows) {
            try {
                rows.add(validateRow(source));
            } catch (IllegalArgumentException error) {
                problems.add(new ImportProblem(source.rowNumber(), error.getMessage()));
            }
        }

        Map<InvoiceKey, List<ValidatedRow>> invoiceGroups = groupRowsByInvoice(rows);
        for (List<ValidatedRow> group : invoiceGroups.values()) {
            LocalDate billDate = group.getFirst().supplierBillDate();
            if (group.size() > 100) {
                for (ValidatedRow row : group.subList(100, group.size())) {
                    problems.add(new ImportProblem(row.rowNumber(),
                            "A supplier bill may contain no more than 100 batch rows."));
                }
            }
            for (ValidatedRow row : group) {
                if (!row.supplierBillDate().equals(billDate)) {
                    problems.add(new ImportProblem(row.rowNumber(),
                            "Rows for one supplier bill must use the same supplier_bill_date."));
                }
            }
        }
        return new Validation(rows, problems.stream()
                .distinct()
                .sorted(Comparator.comparingInt(ImportProblem::row))
                .toList());
    }

    private static ValidatedRow validateRow(CsvImportParser.CsvRow row) {
        String brandName = required(row.field(0), "brand_name", 255);
        String composition = required(row.field(1), "composition", 500);
        String strength = required(row.field(2), "strength", 120);
        String dosageForm = required(row.field(3), "dosage_form", 120);
        String supplierName = required(row.field(4), "supplier_name", 255);
        String billNumber = required(row.field(5), "supplier_bill_number", 120);
        LocalDate supplierBillDate = date(row.field(6), "supplier_bill_date");
        String batchNumber = required(row.field(7), "batch_number", 100);
        LocalDate expiryDate = date(row.field(8), "expiry_date");
        int packSize = positiveInteger(row.field(9), "pack_size");
        int packs = positiveInteger(row.field(10), "packs");
        if ((long) packSize * packs > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("pack_size multiplied by packs must fit in a 32-bit integer.");
        }
        BigDecimal purchasePrice = price(row.field(11), "purchase_price_per_unit");
        BigDecimal mrp = price(row.field(12), "mrp_per_unit");
        return new ValidatedRow(row.rowNumber(), brandName, composition, strength, dosageForm, supplierName,
                billNumber, supplierBillDate, batchNumber, expiryDate, packSize, packs, purchasePrice, mrp);
    }

    private static String required(String value, String name, int maximumLength) {
        String normalized = value.trim();
        if (normalized.isEmpty()) {
            throw new IllegalArgumentException(name + " is required.");
        }
        if (normalized.length() > maximumLength) {
            throw new IllegalArgumentException(name + " must be no more than " + maximumLength + " characters.");
        }
        return normalized;
    }

    private static LocalDate date(String value, String name) {
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException error) {
            throw new IllegalArgumentException(name + " must use YYYY-MM-DD.");
        }
    }

    private static int positiveInteger(String value, String name) {
        if (!value.matches("[0-9]{1,10}")) {
            throw new IllegalArgumentException(name + " must be a positive whole number.");
        }
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 1) {
                throw new IllegalArgumentException(name + " must be a positive whole number.");
            }
            return parsed;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(name + " must be a positive whole number.");
        }
    }

    private static BigDecimal price(String value, String name) {
        if (!value.matches("[0-9]{1,10}(\\.[0-9]{1,2})?")) {
            throw new IllegalArgumentException(name + " must be a valid amount with at most 2 decimal places.");
        }
        try {
            BigDecimal parsed = new BigDecimal(value);
            if (parsed.signum() <= 0 || parsed.compareTo(MAX_PRICE) > 0 || parsed.scale() > 2) {
                throw new IllegalArgumentException(name + " must be greater than zero with at most 2 decimal places.");
            }
            return parsed;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(name + " must be a valid amount.");
        }
    }

    private static String decodeUtf8(byte[] content) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(content))
                .toString();
    }

    private static Map<InvoiceKey, List<ValidatedRow>> groupRowsByInvoice(List<ValidatedRow> rows) {
        return rows.stream().collect(Collectors.groupingBy(
                ValidatedRow::invoiceKey, LinkedHashMap::new, Collectors.toList()));
    }

    private static ImportResult failure(List<ImportProblem> problems) {
        return new ImportResult(false, 0, 0, problems);
    }

    private record Validation(List<ValidatedRow> rows, List<ImportProblem> problems) {
    }

    private record ValidatedRow(
            int rowNumber,
            String brandName,
            String composition,
            String strength,
            String dosageForm,
            String supplierName,
            String supplierBillNumber,
            LocalDate supplierBillDate,
            String batchNumber,
            LocalDate expiryDate,
            int packSize,
            int packs,
            BigDecimal purchasePricePerUnit,
            BigDecimal mrpPerUnit) {
        MedicineKey medicineKey() {
            return new MedicineKey(brandName, composition, strength, dosageForm);
        }

        InvoiceKey invoiceKey() {
            return new InvoiceKey(supplierName, supplierBillNumber);
        }
    }

    private record MedicineKey(String brandName, String composition, String strength, String dosageForm) {
        MedicineKey {
            brandName = canonical(brandName);
            composition = canonical(composition);
            strength = canonical(strength);
            dosageForm = canonical(dosageForm);
        }

        private static String canonical(String value) {
            return value.trim().toLowerCase(Locale.ROOT);
        }
    }

    private record InvoiceKey(String supplierName, String billNumber) {
        InvoiceKey {
            supplierName = supplierName.trim().toLowerCase(Locale.ROOT);
            billNumber = billNumber.trim().toLowerCase(Locale.ROOT);
        }
    }
}
