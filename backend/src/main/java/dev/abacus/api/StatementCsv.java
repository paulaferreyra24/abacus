package dev.abacus.api;

import dev.abacus.domain.Alias;
import dev.abacus.domain.InvalidPeriodException;
import dev.abacus.domain.Money;
import dev.abacus.domain.Statement;
import java.time.Instant;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * A statement as RFC 4180 CSV (ADR-0008): a header, the opening balance, one row per movement
 * oldest first, and the closing balance. Dates are Buenos Aires time with their offset.
 */
final class StatementCsv {

    static final String MEDIA_TYPE = "text/csv;charset=UTF-8";

    static final List<String> HEADER =
            List.of("date", "kind", "counterparty", "description", "amount", "balance_after", "transaction_id");

    private static final DateTimeFormatter DATE = DateTimeFormatter.ISO_OFFSET_DATE_TIME;

    /** Characters that make a spreadsheet treat a cell as a formula. */
    private static final String FORMULA_START = "=+-@\t\r";

    private StatementCsv() {}

    static YearMonth month(String text) {
        try {
            return YearMonth.parse(text);
        } catch (DateTimeParseException e) {
            throw new InvalidPeriodException("A month looks like 2026-11, got " + text);
        }
    }

    static String write(Statement statement) {
        var csv = new StringBuilder();
        row(csv, HEADER);
        row(csv, List.of(date(statement.opensAt()), "OPENING_BALANCE", "", "", "", amount(statement.opening()), ""));
        for (var line : statement.lines()) {
            row(
                    csv,
                    List.of(
                            date(line.postedAt()),
                            line.kind().name(),
                            line.counterparty().map(Alias::value).orElse(""),
                            text(line.description()),
                            amount(line.amount()),
                            amount(line.balanceAfter()),
                            line.transaction().toString()));
        }
        row(csv, List.of(date(statement.closesAt()), "CLOSING_BALANCE", "", "", "", amount(statement.closing()), ""));
        return csv.toString();
    }

    private static String date(Instant instant) {
        return DATE.format(instant.truncatedTo(ChronoUnit.SECONDS).atZone(Statement.ZONE));
    }

    private static String amount(Money money) {
        return money.toPlainString();
    }

    /** Free text a person typed: never let a spreadsheet run it as a formula. */
    static String text(String value) {
        if (!value.isEmpty() && FORMULA_START.indexOf(value.charAt(0)) >= 0) {
            return "'" + value;
        }
        return value;
    }

    private static void row(StringBuilder csv, List<String> cells) {
        for (int i = 0; i < cells.size(); i++) {
            if (i > 0) {
                csv.append(',');
            }
            csv.append(quote(cells.get(i)));
        }
        csv.append("\r\n");
    }

    /** RFC 4180: quote cells with commas, quotes or line breaks, doubling inner quotes. */
    static String quote(String cell) {
        if (cell.indexOf(',') < 0 && cell.indexOf('"') < 0 && cell.indexOf('\n') < 0 && cell.indexOf('\r') < 0) {
            return cell;
        }
        return '"' + cell.replace("\"", "\"\"") + '"';
    }
}
