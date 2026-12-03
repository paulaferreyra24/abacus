package dev.abacus.domain;

/** The refunds of a transfer would add up to more than the transfer itself (US-09 AC2). */
public final class RefundExceedsTransferException extends DomainException {

    public RefundExceedsTransferException(Money transferred, Money alreadyRefunded, Money requested) {
        super("Only " + transferred.minus(alreadyRefunded) + " of this transfer can still be refunded (" + transferred
                + " received, " + alreadyRefunded + " already refunded), requested " + requested);
    }

    @Override
    public String code() {
        return "refund-exceeds-transfer";
    }
}
