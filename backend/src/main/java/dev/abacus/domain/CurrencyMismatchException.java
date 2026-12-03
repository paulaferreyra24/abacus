package dev.abacus.domain;

/** Two amounts or accounts in different currencies were combined. There is no exchange in 1.0. */
public final class CurrencyMismatchException extends DomainException {

    public CurrencyMismatchException(Currency expected, Currency actual) {
        super("Expected " + expected.code() + " but got " + actual.code());
    }

    @Override
    public String code() {
        return "currency-mismatch";
    }
}
