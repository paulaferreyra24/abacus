package dev.abacus.domain;

/** An alias with the wrong length or characters. */
public final class InvalidAliasException extends DomainException {

    public InvalidAliasException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "invalid-alias";
    }
}
