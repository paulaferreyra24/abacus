package dev.abacus.infrastructure;

import dev.abacus.application.Movement;
import dev.abacus.application.MovementPage;
import dev.abacus.application.MovementQuery;
import dev.abacus.application.Movements;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import dev.abacus.domain.TransactionId;
import dev.abacus.domain.TransactionKind;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** History as plain SQL: a read model does not need entities (architecture.md). */
@Repository
class JdbcMovements implements Movements {

    /** One row per entry of the account, with the other side's alias (null for system accounts). */
    private static final String SELECT = """
            SELECT e.id, e.amount, e.balance_after,
                   t.id AS transaction_id, t.kind, t.currency, t.description, t.posted_at, t.refund_of,
                   other.alias AS counterparty
              FROM ledger_entries e
              JOIN ledger_transactions t ON t.id = e.transaction_id
              LEFT JOIN LATERAL (
                    SELECT a.alias
                      FROM ledger_entries o
                      JOIN accounts a ON a.id = o.account_id
                     WHERE o.transaction_id = e.transaction_id AND o.account_id <> e.account_id
                     ORDER BY o.id
                     LIMIT 1) other ON true
             WHERE e.account_id = ?
            """;

    private final JdbcClient jdbc;

    JdbcMovements(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public MovementPage list(AccountId account, MovementQuery query) {
        var sql = new StringBuilder(SELECT);
        var params = new ArrayList<Object>(List.of(account.value()));
        query.before().ifPresent(before -> {
            sql.append(" AND e.id < ?");
            params.add(before);
        });
        query.from().ifPresent(from -> {
            sql.append(" AND t.posted_at >= ?");
            params.add(from.atOffset(ZoneOffset.UTC));
        });
        query.to().ifPresent(to -> {
            sql.append(" AND t.posted_at < ?");
            params.add(to.atOffset(ZoneOffset.UTC));
        });
        // One extra row tells whether there is a next page without a COUNT query.
        sql.append(" ORDER BY e.id DESC LIMIT ?");
        params.add(query.limit() + 1);

        var rows = jdbc.sql(sql.toString())
                .params(params)
                .query(JdbcMovements::movement)
                .list();
        if (rows.size() > query.limit()) {
            var page = rows.subList(0, query.limit());
            return new MovementPage(page, Optional.of(page.getLast().cursor()));
        }
        return new MovementPage(rows, Optional.empty());
    }

    @Override
    public Optional<Movement> find(AccountId account, TransactionId transaction) {
        return jdbc.sql(SELECT + " AND e.transaction_id = ?")
                .params(account.value(), transaction.value())
                .query(JdbcMovements::movement)
                .optional();
    }

    @Override
    public List<Movement> between(AccountId account, Instant from, Instant to) {
        return jdbc.sql(SELECT + " AND t.posted_at >= ? AND t.posted_at < ? ORDER BY e.id")
                .params(account.value(), from.atOffset(ZoneOffset.UTC), to.atOffset(ZoneOffset.UTC))
                .query(JdbcMovements::movement)
                .list();
    }

    @Override
    public Optional<Money> balanceBefore(AccountId account, Instant instant) {
        return jdbc.sql("""
                        SELECT e.balance_after, t.currency
                          FROM ledger_entries e
                          JOIN ledger_transactions t ON t.id = e.transaction_id
                         WHERE e.account_id = ? AND t.posted_at < ?
                         ORDER BY e.id DESC
                         LIMIT 1
                        """)
                .params(account.value(), instant.atOffset(ZoneOffset.UTC))
                .query((rs, row) -> Money.of(rs.getLong("balance_after"), Currency.valueOf(rs.getString("currency"))))
                .optional();
    }

    private static Movement movement(ResultSet rs, int row) throws SQLException {
        var currency = Currency.valueOf(rs.getString("currency"));
        return new Movement(
                new TransactionId(rs.getObject("transaction_id", UUID.class)),
                TransactionKind.valueOf(rs.getString("kind")),
                Money.of(rs.getLong("amount"), currency),
                Money.of(rs.getLong("balance_after"), currency),
                Optional.ofNullable(rs.getString("counterparty")).map(Alias::new),
                rs.getString("description"),
                rs.getObject("posted_at", OffsetDateTime.class).toInstant(),
                rs.getLong("id"),
                Optional.ofNullable(rs.getObject("refund_of", UUID.class)).map(TransactionId::new));
    }
}
