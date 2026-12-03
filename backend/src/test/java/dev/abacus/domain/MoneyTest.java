package dev.abacus.domain;

import static dev.abacus.domain.Currency.ARS;
import static dev.abacus.domain.Currency.USD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class MoneyTest {

    @Nested
    class Parsing {

        @ParameterizedTest
        @CsvSource({"1234.56, 123456", "0.01, 1", "10, 1000", "10.5, 1050", "0, 0", "-3.20, -320"})
        void reads_plain_decimals_into_cents(String text, long cents) {
            assertThat(Money.parse(text, ARS)).isEqualTo(Money.of(cents, ARS));
        }

        @Test
        void rejects_more_decimals_than_the_currency_has_instead_of_rounding() {
            assertThatThrownBy(() -> Money.parse("10.005", ARS))
                    .isInstanceOf(InvalidAmountException.class)
                    .hasMessageContaining("at most 2 decimals");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " 1", "1 ", "1e3", "+1", "1,000.00", "1.", ".5", "abc", "NaN", "--1"})
        void rejects_anything_that_is_not_a_plain_decimal(String text) {
            assertThatThrownBy(() -> Money.parse(text, ARS)).isInstanceOf(InvalidAmountException.class);
        }

        @Test
        void rejects_amounts_that_do_not_fit_in_a_long() {
            assertThatThrownBy(() -> Money.parse("99999999999999999999", ARS))
                    .isInstanceOf(InvalidAmountException.class)
                    .hasMessageContaining("too large");
        }
    }

    @Nested
    class Arithmetic {

        @Test
        void adds_exactly_where_floating_point_does_not() {
            var sum = Money.parse("0.10", ARS).plus(Money.parse("0.20", ARS));

            assertThat(sum).isEqualTo(Money.parse("0.30", ARS));
        }

        @Test
        void subtracts_and_negates() {
            var a = Money.of(500, ARS);
            var b = Money.of(800, ARS);

            assertThat(a.minus(b)).isEqualTo(Money.of(-300, ARS));
            assertThat(a.negate()).isEqualTo(Money.of(-500, ARS));
        }

        @Test
        void throws_on_overflow_instead_of_wrapping_around() {
            var max = Money.of(Long.MAX_VALUE, ARS);

            assertThatThrownBy(() -> max.plus(Money.of(1, ARS))).isInstanceOf(ArithmeticException.class);
            assertThatThrownBy(() -> Money.of(Long.MIN_VALUE, ARS).negate()).isInstanceOf(ArithmeticException.class);
        }

        @Test
        void never_mixes_currencies() {
            assertThatThrownBy(() -> Money.of(100, ARS).plus(Money.of(100, USD)))
                    .isInstanceOf(CurrencyMismatchException.class);
            assertThatThrownBy(() -> Money.of(100, ARS).isGreaterThan(Money.of(1, USD)))
                    .isInstanceOf(CurrencyMismatchException.class);
        }

        @Test
        void compares_and_reports_its_sign() {
            assertThat(Money.of(2, ARS).isGreaterThan(Money.of(1, ARS))).isTrue();
            assertThat(Money.of(1, ARS).isGreaterThan(Money.of(1, ARS))).isFalse();
            assertThat(Money.of(1, ARS).isPositive()).isTrue();
            assertThat(Money.of(-1, ARS).isNegative()).isTrue();
            assertThat(Money.zero(ARS).isZero()).isTrue();
        }
    }

    @Nested
    class Formatting {

        @ParameterizedTest
        @CsvSource({"123456, 1234.56", "5, 0.05", "1000, 10.00", "0, 0.00", "-320, -3.20"})
        void always_shows_the_currency_decimals(long cents, String text) {
            assertThat(Money.of(cents, ARS).toPlainString()).isEqualTo(text);
        }

        @Test
        void round_trips_through_text() {
            var money = Money.of(987654321, ARS);

            assertThat(Money.parse(money.toPlainString(), ARS)).isEqualTo(money);
        }

        @Test
        void includes_the_currency_code_for_people() {
            assertThat(Money.of(1050, USD)).hasToString("10.50 USD");
        }
    }
}
