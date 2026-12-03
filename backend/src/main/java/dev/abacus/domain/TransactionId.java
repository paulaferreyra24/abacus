package dev.abacus.domain;

import java.util.Objects;
import java.util.UUID;

/** Identifies a ledger transaction. */
public record TransactionId(UUID value) {

    public TransactionId {
        Objects.requireNonNull(value, "value");
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
