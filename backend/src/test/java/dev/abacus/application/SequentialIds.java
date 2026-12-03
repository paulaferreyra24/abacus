package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.TransactionId;
import dev.abacus.domain.UserId;
import java.util.UUID;

/** Predictable ids for tests. */
class SequentialIds implements IdGenerator {

    private long next = 100;

    @Override
    public AccountId newAccountId() {
        return new AccountId(new UUID(1, next++));
    }

    @Override
    public TransactionId newTransactionId() {
        return new TransactionId(new UUID(2, next++));
    }

    @Override
    public UserId newUserId() {
        return new UserId(new UUID(3, next++));
    }
}
