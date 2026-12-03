package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.TransactionId;
import java.time.Instant;
import java.util.Optional;

/** Port: keys of movements that already happened (ADR-0005). */
public interface IdempotencyKeys {

    Optional<StoredKey> find(AccountId owner, IdempotencyKey key);

    /** Must run in the same database transaction as the posting it points to. */
    void save(AccountId owner, IdempotencyKey key, String requestHash, TransactionId transaction, Instant at);

    record StoredKey(String requestHash, TransactionId transaction) {}
}
