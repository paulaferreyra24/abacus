package dev.abacus.infrastructure;

import dev.abacus.application.LedgerAudit;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import dev.abacus.domain.Reconciliation.AccountFacts;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Reads the facts reconciliation compares; the domain decides what is a discrepancy (ADR-0008).
 * Sums are cast back to BIGINT in SQL: if one ever overflowed, the query would fail loudly instead
 * of hiding a difference.
 */
@Repository
class JdbcLedgerAudit implements LedgerAudit {

    private final JdbcClient jdbc;

    JdbcLedgerAudit(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public List<Money> totalsPerCurrency() {
        return jdbc.sql("""
                        SELECT t.currency, sum(e.amount)::bigint AS total
                          FROM ledger_entries e
                          JOIN ledger_transactions t ON t.id = e.transaction_id
                         GROUP BY t.currency
                         ORDER BY t.currency
                        """)
                .query((rs, row) -> Money.of(rs.getLong("total"), Currency.valueOf(rs.getString("currency"))))
                .list();
    }

    @Override
    public List<AccountFacts> accounts() {
        return jdbc.sql("""
                        SELECT a.id, a.currency, a.balance,
                               coalesce(sums.total, 0) AS entries_sum,
                               last.balance_after AS last_balance_after
                          FROM accounts a
                          LEFT JOIN (SELECT account_id, sum(amount)::bigint AS total
                                       FROM ledger_entries
                                      GROUP BY account_id) sums ON sums.account_id = a.id
                          LEFT JOIN LATERAL (
                                SELECT e.balance_after
                                  FROM ledger_entries e
                                 WHERE e.account_id = a.id
                                 ORDER BY e.id DESC
                                 LIMIT 1) last ON true
                         ORDER BY a.id
                        """)
                .query((rs, row) -> {
                    var currency = Currency.valueOf(rs.getString("currency"));
                    var last = rs.getObject("last_balance_after", Long.class);
                    return new AccountFacts(
                            new AccountId(rs.getObject("id", UUID.class)),
                            Money.of(rs.getLong("balance"), currency),
                            Money.of(rs.getLong("entries_sum"), currency),
                            Optional.ofNullable(last).map(cents -> Money.of(cents, currency)));
                })
                .list();
    }
}
