package dev.abacus.domain;

import java.time.Instant;

/** The transfer is older than {@link Limits#REFUND_WINDOW} (US-09 AC4). */
public final class RefundWindowClosedException extends DomainException {

    public RefundWindowClosedException(Instant closedAt) {
        super("Transfers can be refunded for " + Limits.REFUND_WINDOW.toDays() + " days; this one could until "
                + closedAt + ". Send the money back as a new transfer instead.");
    }

    @Override
    public String code() {
        return "refund-window-closed";
    }
}
