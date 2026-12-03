package dev.abacus.domain;

/** The amount is malformed, has too many decimals, or is not positive where it must be. */
public final class InvalidAmountException extends DomainException {

    public InvalidAmountException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "invalid-amount";
    }
}
