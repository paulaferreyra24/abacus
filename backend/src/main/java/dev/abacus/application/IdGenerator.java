package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.TransactionId;

/** Port: new identifiers. Injected so that tests can predict them. */
public interface IdGenerator {

    AccountId newAccountId();

    TransactionId newTransactionId();
}
