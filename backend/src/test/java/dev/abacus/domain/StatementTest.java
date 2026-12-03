package dev.abacus.domain;

import static dev.abacus.domain.Fixtures.ars;
import static dev.abacus.domain.Fixtures.transactionId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class StatementTest {

    private static final YearMonth NOVEMBER = YearMonth.of(2026, 11);
    private static final Instant IN_DECEMBER = Instant.parse("2026-12-10T12:00:00Z");

    private static Statement.Line line(String postedAt, String amount, String balanceAfter) {
        return new Statement.Line(
                transactionId(),
                TransactionKind.TRANSFER,
                Instant.parse(postedAt),
                Optional.of(new Alias("bruno.diaz")),
                "",
                ars(amount),
                ars(balanceAfter));
    }

    @Test
    void a_month_runs_from_midnight_to_midnight_in_buenos_aires() {
        var period = Statement.Period.of(NOVEMBER, IN_DECEMBER);

        assertThat(period.start()).isEqualTo(Instant.parse("2026-11-01T03:00:00Z"));
        assertThat(period.end()).isEqualTo(Instant.parse("2026-12-01T03:00:00Z"));
        assertThat(period.contains(Instant.parse("2026-12-01T02:59:59Z")))
                .as("22:59 on 30 November in Buenos Aires")
                .isTrue();
        assertThat(period.contains(Instant.parse("2026-11-01T02:59:59Z"))).isFalse();
    }

    @Test
    void opening_plus_movements_is_the_closing_balance() {
        var period = Statement.Period.of(NOVEMBER, IN_DECEMBER);
        var lines = List.of(
                line("2026-11-03T10:00:00Z", "-20.00", "80.00"), line("2026-11-20T10:00:00Z", "50.50", "130.50"));

        var statement = Statement.of(period, ars("100.00"), lines, IN_DECEMBER);

        assertThat(statement.opening()).isEqualTo(ars("100.00"));
        assertThat(statement.closing()).isEqualTo(ars("130.50"));
        assertThat(statement.net()).isEqualTo(ars("30.50"));
        assertThat(statement.closesAt()).isEqualTo(period.end());
    }

    @Test
    void a_month_without_movements_closes_where_it_opened() {
        var statement = Statement.of(Statement.Period.of(NOVEMBER, IN_DECEMBER), ars("7.00"), List.of(), IN_DECEMBER);

        assertThat(statement.closing()).isEqualTo(ars("7.00"));
        assertThat(statement.lines()).isEmpty();
    }

    @Test
    void the_current_month_closes_now_and_a_future_one_is_refused() {
        var december = YearMonth.of(2026, 12);

        var statement = Statement.of(Statement.Period.of(december, IN_DECEMBER), ars("0"), List.of(), IN_DECEMBER);

        assertThat(statement.closesAt()).isEqualTo(IN_DECEMBER);
        assertThatThrownBy(() -> Statement.Period.of(YearMonth.of(2027, 1), IN_DECEMBER))
                .isInstanceOf(InvalidPeriodException.class)
                .hasMessage("No statement for 2027-01 yet: the latest month is 2026-12");
    }

    @Test
    void the_month_is_decided_in_buenos_aires_not_in_utc() {
        var firstHoursOfDecemberInUtc = Instant.parse("2026-12-01T01:00:00Z");

        assertThatThrownBy(() -> Statement.Period.of(YearMonth.of(2026, 12), firstHoursOfDecemberInUtc))
                .as("still 30 November in Buenos Aires")
                .isInstanceOf(InvalidPeriodException.class);
    }

    @Test
    void refuses_lines_that_do_not_continue_from_the_previous_balance() {
        var period = Statement.Period.of(NOVEMBER, IN_DECEMBER);
        var gap =
                List.of(line("2026-11-03T10:00:00Z", "-20.00", "80.00"), line("2026-11-04T10:00:00Z", "5.00", "90.00"));

        assertThatThrownBy(() -> Statement.of(period, ars("100.00"), gap, IN_DECEMBER))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("expected 85.00 ARS, the ledger says 90.00 ARS");
    }

    @Test
    void refuses_lines_from_another_month() {
        var period = Statement.Period.of(NOVEMBER, IN_DECEMBER);
        var october = List.of(line("2026-10-31T12:00:00Z", "1.00", "1.00"));

        assertThatThrownBy(() -> Statement.of(period, ars("0"), october, IN_DECEMBER))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
