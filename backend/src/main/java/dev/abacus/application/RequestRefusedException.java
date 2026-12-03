package dev.abacus.application;

/** A request refused before the domain rules apply: unknown resources, bad keys. */
public abstract sealed class RequestRefusedException extends RuntimeException
        permits NotFoundException, IdempotencyKeyReusedException, InvalidIdempotencyKeyException {

    protected RequestRefusedException(String message) {
        super(message);
    }

    /** Stable, kebab-case reason for the API. */
    public abstract String code();
}
