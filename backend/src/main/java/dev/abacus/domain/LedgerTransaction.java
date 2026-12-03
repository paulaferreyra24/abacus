package dev.abacus.domain;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * A balanced set of entries recorded together (ADR-0003). It cannot be built unless:
 *
 * <ul>
 *   <li>it has at least two entries, each on a different account;
 *   <li>all entries are in one currency;
 *   <li>the entries add up to exactly zero;
 *   <li>it points at the transfer it corrects if, and only if, it is a refund (ADR-0007).
 * </ul>
 *
 * <p>Breaking one of these is a programming error, not a user error, so it throws {@link
 * IllegalArgumentException}. The database checks the same rules again.
 */
public record LedgerTransaction(
        TransactionId id,
        TransactionKind kind,
        List<Entry> entries,
        String description,
        Instant postedAt,
        Optional<TransactionId> refundOf) {

    public LedgerTransaction {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(refundOf, "refundOf");
        if ((kind == TransactionKind.REFUND) != refundOf.isPresent()) {
            throw new IllegalArgumentException("A refund, and only a refund, points at the transaction it corrects");
        }
        Objects.requireNonNull(description, "description");
        Objects.requireNonNull(postedAt, "postedAt");
        entries = List.copyOf(entries);
        if (entries.size() < 2) {
            throw new IllegalArgumentException("A transaction needs at least two entries, got " + entries.size());
        }
        var currency = entries.getFirst().amount().currency();
        var accounts = new HashSet<AccountId>();
        var sum = Money.zero(currency);
        for (var entry : entries) {
            if (entry.amount().currency() != currency) {
                throw new IllegalArgumentException("All entries must be in " + currency + ": " + entries);
            }
            if (!accounts.add(entry.account())) {
                throw new IllegalArgumentException("Account " + entry.account() + " appears twice: " + entries);
            }
            sum = sum.plus(entry.amount());
        }
        if (!sum.isZero()) {
            throw new IllegalArgumentException("Entries must sum to zero, they sum to " + sum + ": " + entries);
        }
        if (description.length() > Limits.MAX_DESCRIPTION_LENGTH) {
            throw new IllegalArgumentException("Description longer than " + Limits.MAX_DESCRIPTION_LENGTH);
        }
    }

    /** A transaction that corrects no other one. */
    public LedgerTransaction(
            TransactionId id, TransactionKind kind, List<Entry> entries, String description, Instant postedAt) {
        this(id, kind, entries, description, postedAt, Optional.empty());
    }

    public Currency currency() {
        return entries.getFirst().amount().currency();
    }

    /** The amount this transaction moved on an account, if the account is part of it. */
    public Optional<Money> amountFor(AccountId account) {
        return entries.stream()
                .filter(e -> e.account().equals(account))
                .map(Entry::amount)
                .findFirst();
    }
}
