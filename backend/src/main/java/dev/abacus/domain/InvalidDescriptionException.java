package dev.abacus.domain;

/** A movement description that is too long or contains control characters. */
public final class InvalidDescriptionException extends DomainException {

    public InvalidDescriptionException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "invalid-description";
    }
}
