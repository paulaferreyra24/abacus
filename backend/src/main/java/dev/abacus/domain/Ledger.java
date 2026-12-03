package dev.abacus.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * The decisions that move money. Each one checks the rules, builds a balanced {@link
 * LedgerTransaction} and returns the accounts with their new balances. Nothing here reads the
 * clock, generates ids or touches a database: callers pass them in (CLAUDE.md R4).
 *
 * <p>Callers must hold a lock on every account they pass in, so that the balances seen here are
 * still the current ones when the posting is written (ADR-0004).
 */
public final class Ledger {

    private Ledger() {}

    /**
     * Moves money from external funding into a wallet (US-03).
     *
     * @param funding the system account money enters from; it may go negative
     * @param wallet the user account that receives the money
     */
    public static Posting topUp(TransactionId id, Account funding, Account wallet, Money amount, Instant now) {
        requireType(funding, AccountType.SYSTEM);
        requireType(wallet, AccountType.USER);
        requirePositive(amount);
        requireCurrency(wallet, amount);
        var limit = Limits.maxTopUp(amount.currency());
        if (amount.isGreaterThan(limit)) {
            throw new LimitExceededException("Top-up", limit, amount);
        }
        return post(id, TransactionKind.TOP_UP, "Top-up", now, List.of(funding, wallet), amount);
    }

    /**
     * Sends money from one wallet to another (US-04). Either both balances change or neither does.
     *
     * @param description free text from the sender; blank means none
     */
    public static Posting transfer(
            TransactionId id, Account from, Account to, Money amount, String description, Instant now) {
        requirePositive(amount);
        if (from.id().equals(to.id())) {
            throw new SameAccountException();
        }
        requireType(from, AccountType.USER);
        requireType(to, AccountType.USER);
        requireCurrency(from, amount);
        requireCurrency(to, amount);
        return post(id, TransactionKind.TRANSFER, cleanDescription(description), now, List.of(from, to), amount);
    }

    /** Trims the text and rejects what we would not want to show in someone's history. */
    static String cleanDescription(String description) {
        Objects.requireNonNull(description, "description");
        var clean = description.strip();
        if (clean.length() > Limits.MAX_DESCRIPTION_LENGTH) {
            throw new InvalidDescriptionException("Description has " + clean.length() + " characters; the maximum is "
                    + Limits.MAX_DESCRIPTION_LENGTH);
        }
        if (clean.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidDescriptionException("Description cannot contain control characters or line breaks");
        }
        return clean;
    }

    /** Debits the first account and credits the second by {@code amount}. */
    private static Posting post(
            TransactionId id,
            TransactionKind kind,
            String description,
            Instant now,
            List<Account> fromTo,
            Money amount) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(now, "now");
        var entries = List.of(
                new Entry(fromTo.get(0).id(), amount.negate()),
                new Entry(fromTo.get(1).id(), amount));
        var transaction = new LedgerTransaction(id, kind, entries, description, now);
        var after = new ArrayList<Account>(entries.size());
        for (int i = 0; i < entries.size(); i++) {
            after.add(fromTo.get(i).post(entries.get(i).amount()));
        }
        return new Posting(transaction, after);
    }

    private static void requirePositive(Money amount) {
        Objects.requireNonNull(amount, "amount");
        if (!amount.isPositive()) {
            throw new InvalidAmountException("The amount must be greater than zero, got " + amount);
        }
    }

    private static void requireCurrency(Account account, Money amount) {
        if (account.currency() != amount.currency()) {
            throw new CurrencyMismatchException(account.currency(), amount.currency());
        }
    }

    private static void requireType(Account account, AccountType type) {
        Objects.requireNonNull(account, "account");
        if (account.type() != type) {
            throw new IllegalArgumentException(
                    "Account " + account.id() + " must be " + type + ", is " + account.type());
        }
    }
}
