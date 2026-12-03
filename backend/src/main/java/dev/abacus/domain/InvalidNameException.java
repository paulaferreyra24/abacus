package dev.abacus.domain;

/** A display name with the wrong length or characters. */
public final class InvalidNameException extends DomainException {

    public InvalidNameException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "invalid-name";
    }
}
