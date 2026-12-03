package dev.abacus.domain;

import java.util.List;
import java.util.Objects;

/**
 * The outcome of a decision: the transaction to record and the accounts with their new balances.
 * Persistence writes both in one database transaction, or neither.
 */
public record Posting(LedgerTransaction transaction, List<Account> accounts) {

    public Posting {
        Objects.requireNonNull(transaction, "transaction");
        accounts = List.copyOf(accounts);
    }

    public Account account(AccountId id) {
        return accounts.stream()
                .filter(a -> a.id().equals(id))
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Account " + id + " is not part of this posting"));
    }
}
