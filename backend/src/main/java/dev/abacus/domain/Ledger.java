package dev.abacus.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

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
        return post(id, TransactionKind.TOP_UP, "Top-up", now, List.of(funding, wallet), amount, Optional.empty());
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
        return post(
                id,
                TransactionKind.TRANSFER,
                cleanDescription(description),
                now,
                List.of(from, to),
                amount,
                Optional.empty());
    }

    /**
     * Returns part or all of a transfer from its recipient to its sender (US-09, ADR-0007).
     *
     * @param original the transfer being corrected
     * @param alreadyRefunded the total of earlier refunds of {@code original}, read under the
     *     recipient's lock so that concurrent refunds see each other
     * @param recipient the account that received {@code original} and now pays the refund
     * @param sender the account that sent {@code original} and now receives the refund
     * @param description free text from the recipient; blank means "Refund"
     */
    public static Posting refund(
            TransactionId id,
            LedgerTransaction original,
            Money alreadyRefunded,
            Account recipient,
            Account sender,
            Money amount,
            String description,
            Instant now) {
        Objects.requireNonNull(original, "original");
        Objects.requireNonNull(alreadyRefunded, "alreadyRefunded");
        if (original.kind() != TransactionKind.TRANSFER) {
            throw new NotRefundableException("Only transfers can be refunded; this is a " + original.kind());
        }
        var received = original.amountFor(recipient.id())
                .filter(Money::isPositive)
                .orElseThrow(() -> new NotRefundableException("Only the recipient of a transfer can refund it"));
        if (original.amountFor(sender.id()).filter(Money::isNegative).isEmpty()) {
            throw new IllegalArgumentException("Account " + sender.id() + " did not send " + original.id());
        }
        requirePositive(amount);
        requireCurrency(recipient, amount);
        requireCurrency(sender, amount);
        var closesAt = original.postedAt().plus(Limits.REFUND_WINDOW);
        if (!now.isBefore(closesAt)) {
            throw new RefundWindowClosedException(closesAt);
        }
        if (alreadyRefunded.plus(amount).isGreaterThan(received)) {
            throw new RefundExceedsTransferException(received, alreadyRefunded, amount);
        }
        var text = cleanDescription(description);
        return post(
                id,
                TransactionKind.REFUND,
                text.isEmpty() ? "Refund" : text,
                now,
                List.of(recipient, sender),
                amount,
                Optional.of(original.id()));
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
            Money amount,
            Optional<TransactionId> refundOf) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(now, "now");
        var entries = List.of(
                new Entry(fromTo.get(0).id(), amount.negate()),
                new Entry(fromTo.get(1).id(), amount));
        var transaction = new LedgerTransaction(id, kind, entries, description, now, refundOf);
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
