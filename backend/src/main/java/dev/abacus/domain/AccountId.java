package dev.abacus.domain;

import java.util.Objects;
import java.util.UUID;

/** Identifies an account. Ordered, so that locks can always be taken in the same order (ADR-0004). */
public record AccountId(UUID value) implements Comparable<AccountId> {

    public AccountId {
        Objects.requireNonNull(value, "value");
    }

    @Override
    public int compareTo(AccountId other) {
        return value.compareTo(other.value);
    }

    @Override
    public String toString() {
        return value.toString();
    }
}
