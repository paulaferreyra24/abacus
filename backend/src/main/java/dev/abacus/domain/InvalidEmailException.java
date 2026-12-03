package dev.abacus.domain;

/** An email that is not shaped like one. */
public final class InvalidEmailException extends DomainException {

    public InvalidEmailException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "invalid-email";
    }
}
