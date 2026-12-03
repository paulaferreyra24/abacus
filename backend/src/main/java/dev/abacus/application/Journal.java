package dev.abacus.application;

import dev.abacus.domain.Currency;
import dev.abacus.domain.LedgerTransaction;
import dev.abacus.domain.Money;
import dev.abacus.domain.TransactionId;
import java.util.Optional;

/** Port: whole ledger transactions, as the refund rules need them (ADR-0007). */
public interface Journal {

    /** The transaction with all its entries. */
    Optional<LedgerTransaction> find(TransactionId id);

    /**
     * The total already refunded of a transfer. Read it while holding the recipient's lock, so
     * that a refund committing concurrently is counted.
     */
    Money refunded(TransactionId transfer, Currency currency);
}
