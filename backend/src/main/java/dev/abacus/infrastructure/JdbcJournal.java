package dev.abacus.infrastructure;

import dev.abacus.application.Journal;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Entry;
import dev.abacus.domain.LedgerTransaction;
import dev.abacus.domain.Money;
import dev.abacus.domain.TransactionId;
import dev.abacus.domain.TransactionKind;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Whole ledger transactions rebuilt from their rows, for the refund rules (ADR-0007). */
@Repository
class JdbcJournal implements Journal {

    private final JdbcClient jdbc;

    JdbcJournal(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    private record Header(
            TransactionKind kind,
            Currency currency,
            String description,
            OffsetDateTime postedAt,
            Optional<TransactionId> refundOf) {}

    @Override
    public Optional<LedgerTransaction> find(TransactionId id) {
        var header = jdbc.sql("""
                        SELECT kind, currency, description, posted_at, refund_of
                          FROM ledger_transactions
                         WHERE id = ?
                        """)
                .param(id.value())
                .query((rs, row) -> new Header(
                        TransactionKind.valueOf(rs.getString("kind")),
                        Currency.valueOf(rs.getString("currency")),
                        rs.getString("description"),
                        rs.getObject("posted_at", OffsetDateTime.class),
                        Optional.ofNullable(rs.getObject("refund_of", UUID.class))
                                .map(TransactionId::new)))
                .optional();
        return header.map(h -> {
            var entries = jdbc.sql("SELECT account_id, amount FROM ledger_entries WHERE transaction_id = ? ORDER BY id")
                    .param(id.value())
                    .query((rs, row) -> new Entry(
                            new AccountId(rs.getObject("account_id", UUID.class)),
                            Money.of(rs.getLong("amount"), h.currency())))
                    .list();
            return new LedgerTransaction(
                    id, h.kind(), entries, h.description(), h.postedAt().toInstant(), h.refundOf());
        });
    }

    @Override
    public Money refunded(TransactionId transfer, Currency currency) {
        var cents = jdbc.sql("""
                        SELECT coalesce(sum(e.amount), 0)
                          FROM ledger_transactions t
                          JOIN ledger_entries e ON e.transaction_id = t.id AND e.amount > 0
                         WHERE t.refund_of = ?
                        """).param(transfer.value()).query(Long.class).single();
        return Money.of(cents, currency);
    }
}
