package dev.abacus.domain;

import java.util.Objects;

/** One line of a ledger transaction: a signed, non-zero amount on one account. */
public record Entry(AccountId account, Money amount) {

    public Entry {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(amount, "amount");
        if (amount.isZero()) {
            throw new IllegalArgumentException("A ledger entry cannot be zero");
        }
    }
}
