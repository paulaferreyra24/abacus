package dev.abacus.domain;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * One month of one account (US-08, ADR-0008): the opening balance, every movement oldest first
 * and the closing balance. It cannot be built unless every line continues from the balance
 * before it, so opening + movements = closing always holds.
 *
 * @param closesAt the end of the month, or the moment it was produced for the current month
 */
public record Statement(
        YearMonth month, Instant opensAt, Instant closesAt, Money opening, List<Line> lines, Money closing) {

    /** Months are calendar months where ARS wallet holders live. */
    public static final ZoneId ZONE = ZoneId.of("America/Argentina/Buenos_Aires");

    /**
     * One movement on the statement.
     *
     * @param amount signed: negative when money left the account
     * @param counterparty the other wallet's alias; empty for top-ups
     */
    public record Line(
            TransactionId transaction,
            TransactionKind kind,
            Instant postedAt,
            Optional<Alias> counterparty,
            String description,
            Money amount,
            Money balanceAfter) {

        public Line {
            Objects.requireNonNull(transaction, "transaction");
            Objects.requireNonNull(kind, "kind");
            Objects.requireNonNull(postedAt, "postedAt");
            Objects.requireNonNull(counterparty, "counterparty");
            Objects.requireNonNull(description, "description");
            Objects.requireNonNull(amount, "amount");
            Objects.requireNonNull(balanceAfter, "balanceAfter");
        }
    }

    /** The instants a month covers: from {@code start} inclusive to {@code end} exclusive. */
    public record Period(YearMonth month, Instant start, Instant end) {

        /**
         * @throws InvalidPeriodException if the month has not started yet at {@code now}
         */
        public static Period of(YearMonth month, Instant now) {
            Objects.requireNonNull(month, "month");
            var current = YearMonth.from(now.atZone(ZONE));
            if (month.isAfter(current)) {
                throw new InvalidPeriodException("No statement for " + month + " yet: the latest month is " + current);
            }
            return new Period(
                    month,
                    month.atDay(1).atStartOfDay(ZONE).toInstant(),
                    month.plusMonths(1).atDay(1).atStartOfDay(ZONE).toInstant());
        }

        public boolean contains(Instant instant) {
            return !instant.isBefore(start) && instant.isBefore(end);
        }
    }

    public Statement {
        Objects.requireNonNull(month, "month");
        Objects.requireNonNull(opensAt, "opensAt");
        Objects.requireNonNull(closesAt, "closesAt");
        Objects.requireNonNull(opening, "opening");
        Objects.requireNonNull(closing, "closing");
        lines = List.copyOf(lines);
        var running = opening;
        for (var line : lines) {
            running = running.plus(line.amount());
            if (!running.equals(line.balanceAfter())) {
                throw new IllegalStateException("Statement does not add up at " + line.transaction() + ": expected "
                        + running + ", the ledger says " + line.balanceAfter());
            }
        }
        if (!running.equals(closing)) {
            throw new IllegalStateException(
                    "Opening " + opening + " plus movements is " + running + ", not the closing " + closing);
        }
    }

    /**
     * Builds the statement for {@code period} from the balance before it and its movements.
     *
     * @throws IllegalStateException if the lines do not continue from each other: the ledger and
     *     the stored balances disagree, which reconciliation reports
     */
    public static Statement of(Period period, Money opening, List<Line> lines, Instant now) {
        for (var line : lines) {
            if (!period.contains(line.postedAt())) {
                throw new IllegalArgumentException(line.transaction() + " is outside " + period.month());
            }
        }
        var closing = lines.isEmpty() ? opening : lines.getLast().balanceAfter();
        var closesAt = now.isBefore(period.end()) ? now : period.end();
        return new Statement(period.month(), period.start(), closesAt, opening, lines, closing);
    }

    /** The sum of all movements in the month. */
    public Money net() {
        return closing.minus(opening);
    }
}
