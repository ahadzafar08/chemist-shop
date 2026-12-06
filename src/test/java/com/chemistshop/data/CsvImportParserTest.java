package com.chemistshop.data;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CsvImportParserTest {

    private final CsvImportParser parser = new CsvImportParser();
    private final String header = String.join(",", CsvImportParser.HEADERS);

    @Test
    void parsesQuotedFieldsAndUtf8Bom() {
        CsvImportParser.ParseResult result = parser.parse("\uFEFF" + header
                + "\r\n\"Made-up, Brand\",made-up ingredient,10 mg,Tablet,Supplier A,INV-1,"
                + "2026-03-16,LOT-1,2028-03-16,10,5,2.50,3.00\r\n");

        assertThat(result.problems()).isEmpty();
        assertThat(result.rows()).singleElement()
                .satisfies(row -> {
                    assertThat(row.rowNumber()).isEqualTo(2);
                    assertThat(row.field(0)).isEqualTo("Made-up, Brand");
                    assertThat(row.field(7)).isEqualTo("LOT-1");
                });
    }

    @Test
    void supportsEscapedQuotesAndNewlinesInsideQuotedFields() {
        CsvImportParser.ParseResult result = parser.parse(header
                + "\n\"Made-up \"\"Brand\"\"\",ingredient,10 mg,Tablet,Supplier A,INV-1,2026-03-16,"
                + "LOT-1,2028-03-16,10,5,2.50,3.00\n");

        assertThat(result.problems()).isEmpty();
        assertThat(result.rows()).singleElement()
                .extracting(row -> row.field(0))
                .isEqualTo("Made-up \"Brand\"");
    }

    @Test
    void reportsMalformedQuotesAndWrongColumnCounts() {
        CsvImportParser.ParseResult malformed = parser.parse(header
                + "\n\"broken,ingredient,10 mg,Tablet,Supplier A,INV-1,2026-03-16,LOT-1,"
                + "2028-03-16,10,5,2.50,3.00\n");
        CsvImportParser.ParseResult wrongColumns = parser.parse(header + "\nonly,three,columns\n");

        assertThat(malformed.problems()).singleElement()
                .satisfies(problem -> assertThat(problem.row()).isEqualTo(2));
        assertThat(wrongColumns.problems()).singleElement()
                .satisfies(problem -> {
                    assertThat(problem.row()).isEqualTo(2);
                    assertThat(problem.message()).contains("Expected 13 columns");
                });
    }
}
