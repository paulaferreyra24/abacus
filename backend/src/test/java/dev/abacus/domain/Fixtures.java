package dev.abacus.domain;

import java.time.Instant;
import java.util.UUID;

/** Small builders shared by the domain tests. */
final class Fixtures {

    static final Instant NOW = Instant.parse("2026-12-02T15:00:00Z");

    private Fixtures() {}

    static Money ars(String amount) {
        return Money.parse(amount, Currency.ARS);
    }

    static AccountId accountId() {
        return new AccountId(UUID.randomUUID());
    }

    static TransactionId transactionId() {
        return new TransactionId(UUID.randomUUID());
    }

    static Account wallet(String balance) {
        return new Account(accountId(), AccountType.USER, ars(balance));
    }

    static Account funding() {
        return Account.open(accountId(), AccountType.SYSTEM, Currency.ARS);
    }
}
