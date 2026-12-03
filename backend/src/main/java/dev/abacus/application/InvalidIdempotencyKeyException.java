package dev.abacus.application;

/** The Idempotency-Key header is missing or malformed. */
public final class InvalidIdempotencyKeyException extends RequestRefusedException {

    public InvalidIdempotencyKeyException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "invalid-idempotency-key";
    }
}
