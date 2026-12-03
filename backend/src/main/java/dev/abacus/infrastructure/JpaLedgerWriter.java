package dev.abacus.infrastructure;

import dev.abacus.application.LedgerWriter;
import dev.abacus.domain.Posting;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Repository;

@Repository
class JpaLedgerWriter implements LedgerWriter {

    private final EntityManager em;
    private final JpaAccounts accounts;

    JpaLedgerWriter(EntityManager em, JpaAccounts accounts) {
        this.em = em;
        this.accounts = accounts;
    }

    /**
     * Writes the transaction, its entries with the balance after each one, and the new balances.
     * Flushes at the end so that JDBC reads in the same transaction (history, idempotency keys)
     * see the rows. The database checks at commit that the entries balance.
     */
    @Override
    public void record(Posting posting) {
        var transaction = posting.transaction();
        em.persist(new LedgerTransactionEntity(transaction));
        // Entries use IDENTITY ids and are inserted immediately; their transaction row must exist first.
        em.flush();
        for (var entry : transaction.entries()) {
            var after = posting.account(entry.account());
            em.persist(new LedgerEntryEntity(
                    transaction.id().value(),
                    entry.account().value(),
                    entry.amount().minorUnits(),
                    after.balance().minorUnits()));
            accounts.managed(after.id()).setBalance(after.balance());
        }
        em.flush();
    }
}
