package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.Money;
import dev.abacus.domain.TransactionId;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Port: read side of the ledger, as one account sees it. */
public interface Movements {

    /** Newest first, at most {@code query.limit()} items. */
    MovementPage list(AccountId account, MovementQuery query);

    /** One transaction as seen from one of its accounts. */
    Optional<Movement> find(AccountId account, TransactionId transaction);

    /** Every movement posted in {@code [from, to)}, oldest first: one statement month (US-08). */
    List<Movement> between(AccountId account, Instant from, Instant to);

    /** The balance after the account's last entry posted before {@code instant}; empty if none. */
    Optional<Money> balanceBefore(AccountId account, Instant instant);
}
