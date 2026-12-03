package dev.abacus.domain;

import java.util.Objects;

/**
 * An account and its current balance. Immutable: posting an amount returns a new account.
 *
 * <p>The balance is a cache of the sum of the account's ledger entries; reconciliation checks it.
 */
public record Account(AccountId id, AccountType type, Money balance) {

    public Account {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(balance, "balance");
        if (balance.isNegative() && !type.mayGoNegative()) {
            throw new IllegalArgumentException("A " + type + " account cannot have a negative balance: " + balance);
        }
    }

    public static Account open(AccountId id, AccountType type, Currency currency) {
        return new Account(id, type, Money.zero(currency));
    }

    public Currency currency() {
        return balance.currency();
    }

    /**
     * Applies one ledger entry: positive amounts credit, negative amounts debit.
     *
     * @throws InsufficientFundsException if a user account would go below zero
     * @throws CurrencyMismatchException if the amount is in another currency
     */
    public Account post(Money amount) {
        var after = balance.plus(amount);
        if (after.isNegative() && !type.mayGoNegative()) {
            throw new InsufficientFundsException(id, balance, amount.negate());
        }
        return new Account(id, type, after);
    }
}
