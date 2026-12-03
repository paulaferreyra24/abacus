package dev.abacus.domain;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * An exact amount of money: a whole number of minor units (cents) and its currency (ADR-0002).
 *
 * <p>Arithmetic throws on overflow instead of wrapping around, and refuses to mix currencies.
 * Decimal text is only parsed and formatted here, at the edges of the system.
 */
public record Money(long minorUnits, Currency currency) {

    /** Plain decimal notation: optional minus, digits, optional fraction. No exponent, no grouping. */
    private static final Pattern DECIMAL = Pattern.compile("-?\\d{1,30}(\\.\\d{1,30})?");

    public Money {
        Objects.requireNonNull(currency, "currency");
    }

    public static Money of(long minorUnits, Currency currency) {
        return new Money(minorUnits, currency);
    }

    public static Money zero(Currency currency) {
        return new Money(0, currency);
    }

    /**
     * Parses {@code "1234.56"}. More decimals than the currency allows are rejected, never rounded:
     * a client that sends {@code "10.005"} has a bug we want to hear about.
     */
    public static Money parse(String text, Currency currency) {
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(currency, "currency");
        if (!DECIMAL.matcher(text).matches()) {
            throw new InvalidAmountException("'" + text + "' is not a plain decimal amount like 1234.56");
        }
        var value = new BigDecimal(text);
        if (value.scale() > currency.scale()) {
            throw new InvalidAmountException(
                    currency.code() + " amounts have at most " + currency.scale() + " decimals: '" + text + "'");
        }
        try {
            return new Money(value.movePointRight(currency.scale()).longValueExact(), currency);
        } catch (ArithmeticException tooLarge) {
            throw new InvalidAmountException("'" + text + "' is too large");
        }
    }

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(minorUnits, other.minorUnits), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(minorUnits, other.minorUnits), currency);
    }

    public Money negate() {
        return new Money(Math.negateExact(minorUnits), currency);
    }

    public boolean isPositive() {
        return minorUnits > 0;
    }

    public boolean isNegative() {
        return minorUnits < 0;
    }

    public boolean isZero() {
        return minorUnits == 0;
    }

    public boolean isGreaterThan(Money other) {
        requireSameCurrency(other);
        return minorUnits > other.minorUnits;
    }

    /** {@code "1234.56"}: exactly as many decimals as the currency has. */
    public String toPlainString() {
        return BigDecimal.valueOf(minorUnits, currency.scale()).toPlainString();
    }

    @Override
    public String toString() {
        return toPlainString() + " " + currency.code();
    }

    private void requireSameCurrency(Money other) {
        Objects.requireNonNull(other, "other");
        if (other.currency != currency) {
            throw new CurrencyMismatchException(currency, other.currency);
        }
    }
}
