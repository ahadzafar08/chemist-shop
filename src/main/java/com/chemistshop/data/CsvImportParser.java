package com.chemistshop.data;

import java.util.ArrayList;
import java.util.List;

final class CsvImportParser {

    static final List<String> HEADERS = List.of(
            "brand_name",
            "composition",
            "strength",
            "dosage_form",
            "supplier_name",
            "supplier_bill_number",
            "supplier_bill_date",
            "batch_number",
            "expiry_date",
            "pack_size",
            "packs",
            "purchase_price_per_unit",
            "mrp_per_unit");

    ParseResult parse(String text) {
        if (text.startsWith("\uFEFF")) {
            text = text.substring(1);
        }
        List<ImportProblem> problems = new ArrayList<>();
        List<CsvRecord> records = parseRecords(text, problems);
        if (!problems.isEmpty()) {
            return new ParseResult(List.of(), problems);
        }
        if (records.isEmpty()) {
            return new ParseResult(List.of(), List.of(new ImportProblem(1, "The CSV file is empty.")));
        }
        if (!records.getFirst().fields().stream().map(String::trim).toList().equals(HEADERS)) {
            return new ParseResult(List.of(), List.of(new ImportProblem(
                    1, "The CSV header does not match the provided template.")));
        }

        List<CsvRow> rows = new ArrayList<>();
        for (int index = 1; index < records.size(); index++) {
            CsvRecord record = records.get(index);
            if (record.fields().size() == 1 && record.fields().getFirst().isBlank()) {
                continue;
            }
            if (record.fields().size() != HEADERS.size()) {
                problems.add(new ImportProblem(record.rowNumber(),
                        "Expected " + HEADERS.size() + " columns but found " + record.fields().size() + "."));
                continue;
            }
            rows.add(new CsvRow(record.rowNumber(), record.fields().stream().map(String::trim).toList()));
            if (rows.size() > 10_000) {
                problems.add(new ImportProblem(record.rowNumber(), "A CSV file may contain at most 10,000 rows."));
                return new ParseResult(List.of(), problems);
            }
        }
        if (rows.isEmpty() && problems.isEmpty()) {
            problems.add(new ImportProblem(2, "The CSV file contains no data rows."));
        }
        return new ParseResult(rows, problems);
    }

    private static List<CsvRecord> parseRecords(String text, List<ImportProblem> problems) {
        List<CsvRecord> records = new ArrayList<>();
        List<String> fields = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean quoted = false;
        boolean closedQuote = false;
        int lineNumber = 1;
        int recordStart = 1;

        for (int index = 0; index < text.length(); index++) {
            char current = text.charAt(index);
            if (quoted) {
                if (current == '"') {
                    if (index + 1 < text.length() && text.charAt(index + 1) == '"') {
                        field.append('"');
                        index++;
                    } else {
                        quoted = false;
                        closedQuote = true;
                    }
                } else {
                    field.append(current);
                    if (current == '\n') {
                        lineNumber++;
                    } else if (current == '\r') {
                        if (index + 1 < text.length() && text.charAt(index + 1) == '\n') {
                            field.setLength(field.length() - 1);
                            field.append('\n');
                            index++;
                        }
                        lineNumber++;
                    }
                }
                continue;
            }

            if (closedQuote && current != ',' && current != '\r' && current != '\n'
                    && !Character.isWhitespace(current)) {
                problems.add(new ImportProblem(recordStart, "Unexpected character after a quoted CSV field."));
                return records;
            }
            if (closedQuote && Character.isWhitespace(current) && current != '\r' && current != '\n') {
                continue;
            }
            if (current == '"' && field.isEmpty()) {
                quoted = true;
                continue;
            }
            if (current == '"') {
                problems.add(new ImportProblem(recordStart, "A quote appears in an unquoted CSV field."));
                return records;
            }
            if (current == ',') {
                fields.add(field.toString());
                field.setLength(0);
                closedQuote = false;
                continue;
            }
            if (current == '\r' || current == '\n') {
                if (current == '\r' && index + 1 < text.length() && text.charAt(index + 1) == '\n') {
                    index++;
                }
                fields.add(field.toString());
                records.add(new CsvRecord(recordStart, List.copyOf(fields)));
                fields.clear();
                field.setLength(0);
                closedQuote = false;
                lineNumber++;
                recordStart = lineNumber;
                continue;
            }
            field.append(current);
        }

        if (quoted) {
            problems.add(new ImportProblem(recordStart, "A quoted CSV field is not closed."));
            return records;
        }
        if (!fields.isEmpty() || !field.isEmpty() || closedQuote) {
            fields.add(field.toString());
            records.add(new CsvRecord(recordStart, List.copyOf(fields)));
        }
        return records;
    }

    record CsvRow(int rowNumber, List<String> fields) {
        String field(int index) {
            return fields.get(index);
        }
    }

    record ParseResult(List<CsvRow> rows, List<ImportProblem> problems) {
    }

    private record CsvRecord(int rowNumber, List<String> fields) {
    }
}
