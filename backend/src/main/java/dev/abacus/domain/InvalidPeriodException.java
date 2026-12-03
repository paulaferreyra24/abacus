package dev.abacus.domain;

/** A statement was asked for a month that has not started yet. */
public final class InvalidPeriodException extends DomainException {

    public InvalidPeriodException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "invalid-period";
    }
}
