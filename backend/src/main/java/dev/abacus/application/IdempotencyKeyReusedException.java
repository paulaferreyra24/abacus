package dev.abacus.application;

/** The key already belongs to a different request (ADR-0005). */
public final class IdempotencyKeyReusedException extends RequestRefusedException {

    public IdempotencyKeyReusedException() {
        super("This Idempotency-Key was already used for a different request");
    }

    @Override
    public String code() {
        return "idempotency-key-reused";
    }
}
