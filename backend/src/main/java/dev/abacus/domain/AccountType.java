package dev.abacus.domain;

/** Who owns an account, which decides whether its balance may go below zero (ADR-0003). */
public enum AccountType {
    /** A person's wallet. Never negative. */
    USER,
    /** Where money enters or leaves the system, such as external funding. May be negative. */
    SYSTEM;

    public boolean mayGoNegative() {
        return this == SYSTEM;
    }
}
