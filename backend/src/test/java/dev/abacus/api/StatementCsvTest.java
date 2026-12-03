package dev.abacus.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.abacus.domain.InvalidPeriodException;
import java.time.YearMonth;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class StatementCsvTest {

    @ParameterizedTest
    @ValueSource(strings = {"=1+1", "+1", "-1", "@SUM(A1)", "\tx", "\rx"})
    void text_that_a_spreadsheet_would_run_is_neutralised(String text) {
        assertThat(StatementCsv.text(text)).isEqualTo("'" + text);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Pizza", "", "1+1=2", "a-b"})
    void ordinary_text_is_left_alone(String text) {
        assertThat(StatementCsv.text(text)).isEqualTo(text);
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = '|',
            value = {"plain|plain", "a,b|\"a,b\"", "say \"hi\"|\"say \"\"hi\"\"\"", "-20.50|-20.50"})
    void quotes_only_what_rfc_4180_requires(String cell, String expected) {
        assertThat(StatementCsv.quote(cell)).isEqualTo(expected);
    }

    @ParameterizedTest
    @ValueSource(strings = {"2026-13", "2026-1", "november", ""})
    void a_month_must_look_like_year_dash_month(String text) {
        assertThatThrownBy(() -> StatementCsv.month(text)).isInstanceOf(InvalidPeriodException.class);
    }

    @Test
    void reads_a_month() {
        assertThat(StatementCsv.month("2026-11")).isEqualTo(YearMonth.of(2026, 11));
    }
}
