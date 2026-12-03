package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.TransactionId;
import dev.abacus.domain.UserId;

/** Port: new identifiers. Injected so that tests can predict them. */
public interface IdGenerator {

    AccountId newAccountId();

    TransactionId newTransactionId();

    UserId newUserId();
}
