package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.TransactionId;
import java.util.Optional;

/** Port: read side of the ledger, as one account sees it. */
public interface Movements {

    /** Newest first, at most {@code query.limit()} items. */
    MovementPage list(AccountId account, MovementQuery query);

    /** One transaction as seen from one of its accounts. */
    Optional<Movement> find(AccountId account, TransactionId transaction);
}
