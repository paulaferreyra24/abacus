package dev.abacus.domain;

/** The transaction exists but this wallet cannot refund it: not a transfer, or not received. */
public final class NotRefundableException extends DomainException {

    public NotRefundableException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "not-refundable";
    }
}
