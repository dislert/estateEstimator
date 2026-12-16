package com.example.estateestimator.admin.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.junit.jupiter.api.Test;

class HudCsvParserTest {

    private final HudCsvParser parser = new HudCsvParser();

    @Test
    void parsesHeadersAliasesAndQuotedMoney() {
        HudCsvParser.Result result = parser.parse("""
                ZIP Code,BR,FMR,Fiscal Year
                23220,1,"$1,050.00",2026
                23220,4,"$1,900.00",2026
                """);

        assertThat(result.errors()).isEmpty();
        assertThat(result.rows()).hasSize(2);
        assertThat(result.rows().get(0).zipCode()).isEqualTo("23220");
        assertThat(result.rows().get(0).bedrooms()).isEqualTo(1);
        assertThat(result.rows().get(0).medianRent()).isEqualByComparingTo(new BigDecimal("1050.00"));
        assertThat(result.rows().get(0).fiscalYear()).isEqualTo(2026);
        assertThat(result.rows().get(1).bedrooms()).isEqualTo(4);
    }

    @Test
    void reportsMissingHeaderColumns() {
        HudCsvParser.Result result = parser.parse("zip_code,bedrooms\n23220,2\n");

        assertThat(result.rows()).isEmpty();
        assertThat(result.errors()).containsKey("file");
        assertThat(result.errors().get("file")).contains("median_rent").contains("fiscal_year");
    }

    @Test
    void reportsInvalidRowsAndDuplicatesWithLineNumbers() {
        HudCsvParser.Result result = parser.parse("""
                zip_code,bedrooms,median_rent,fiscal_year
                23220,5,1250,2026
                23220,2,-10,2026
                23220,2,1250,1800
                abc,2,1250,2026
                abc,2,1400,2026
                """);

        assertThat(result.rows()).hasSize(1);
        assertThat(result.errors()).containsKeys("row 2", "row 3", "row 4", "row 6");
        assertThat(result.errors().get("row 2")).contains("bedrooms");
        assertThat(result.errors().get("row 3")).contains("median_rent");
        assertThat(result.errors().get("row 4")).contains("fiscal_year");
        assertThat(result.errors().get("row 6")).contains("duplicate");
    }

    @Test
    void rejectsEmptyFileAndEmptyData() {
        assertThat(parser.parse("").errors()).containsKey("file");
        assertThat(parser.parse("zip_code,bedrooms,median_rent,fiscal_year\n").errors())
                .containsEntry("file", "CSV has no data rows");
    }
}
