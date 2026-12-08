package dev.abacus.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.abacus.TestcontainersConfiguration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.support.JdbcTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The database's own line of defence (ADR-0003, ADR-0007): these tests bypass the domain on purpose and
 * write bad data straight into the tables. Every attempt must fail.
 *
 * <p>They run on a database of their own, migrated by Flyway, not on the one the other integration
 * tests share: what they commit (balances without entries, a second funding account) breaks the
 * ledger's invariants on purpose, and the ledger cannot be cleaned up afterwards.
 */
@Testcontainers
class LedgerSchemaIT {

    private static final OffsetDateTime NOW = OffsetDateTime.of(2026, 12, 2, 15, 0, 0, 0, ZoneOffset.UTC);

    @Container
    static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(DockerImageName.parse(TestcontainersConfiguration.POSTGRES_IMAGE));

    private static JdbcClient jdbc;
    private static TransactionTemplate tx;

    @BeforeAll
    static void migrate() {
        var dataSource =
                new DriverManagerDataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
        Flyway.configure().dataSource(dataSource).load().migrate();
        jdbc = JdbcClient.create(dataSource);
        tx = new TransactionTemplate(new JdbcTransactionManager(dataSource));
    }

    private UUID ana;
    private UUID bruno;

    @BeforeEach
    void two_accounts() {
        ana = account("USER", "ARS", 1000);
        bruno = account("USER", "ARS", 0);
    }

    private UUID account(String type, String currency, long balance) {
        var id = UUID.randomUUID();
        var alias = type.equals("USER") ? "t" + id.toString().replace("-", "").substring(0, 20) : null;
        jdbc.sql("INSERT INTO accounts (id, type, currency, balance, alias, created_at) VALUES (?, ?, ?, ?, ?, ?)")
                .params(id, type, currency, balance, alias, NOW)
                .update();
        return id;
    }

    private UUID transaction() {
        var id = UUID.randomUUID();
        jdbc.sql(
                        "INSERT INTO ledger_transactions (id, kind, currency, description, posted_at) VALUES (?, 'TRANSFER', 'ARS', '', ?)")
                .params(id, NOW)
                .update();
        return id;
    }

    private void entry(UUID transaction, UUID account, long amount) {
        jdbc.sql("INSERT INTO ledger_entries (transaction_id, account_id, amount, balance_after) VALUES (?, ?, ?, 0)")
                .params(transaction, account, amount)
                .update();
    }

    /** A valid two-entry transaction, committed. */
    private UUID balancedTransaction() {
        return tx.execute(status -> {
            var id = transaction();
            entry(id, ana, -100);
            entry(id, bruno, 100);
            return id;
        });
    }

    @Test
    void accepts_a_balanced_transaction() {
        var id = balancedTransaction();

        assertThat(jdbc.sql("SELECT sum(amount) FROM ledger_entries WHERE transaction_id = ?")
                        .param(id)
                        .query(Long.class)
                        .single())
                .isZero();
    }

    @Test
    void rejects_a_transaction_whose_entries_do_not_sum_to_zero_at_commit() {
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    var id = transaction();
                    entry(id, ana, -100);
                    entry(id, bruno, 99);
                }))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("unbalanced ledger transaction");
    }

    @Test
    void rejects_a_transaction_with_a_single_entry() {
        assertThatThrownBy(() -> tx.executeWithoutResult(status -> entry(transaction(), ana, -100)))
                .hasMessageContaining("unbalanced ledger transaction");
    }

    @Test
    void rejects_entries_on_an_account_in_another_currency() {
        var dollars = account("USER", "USD", 0);

        assertThatThrownBy(() -> tx.executeWithoutResult(status -> {
                    var id = transaction();
                    entry(id, ana, -100);
                    entry(id, dollars, 100);
                }))
                .hasMessageContaining("in another currency");
    }

    @Test
    void entries_can_never_be_updated_deleted_or_truncated() {
        var id = balancedTransaction();

        assertThatThrownBy(() -> jdbc.sql("UPDATE ledger_entries SET amount = -1 WHERE transaction_id = ?")
                        .param(id)
                        .update())
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM ledger_entries WHERE transaction_id = ?")
                        .param(id)
                        .update())
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("DELETE FROM ledger_transactions WHERE id = ?")
                        .param(id)
                        .update())
                .hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.sql("TRUNCATE ledger_entries CASCADE").update())
                .hasMessageContaining("append-only");
    }

    @Test
    void a_user_balance_can_never_be_negative() {
        assertThatThrownBy(() -> jdbc.sql("UPDATE accounts SET balance = -1 WHERE id = ?")
                        .param(ana)
                        .update())
                .hasMessageContaining("user_balance_never_negative");
    }

    @Test
    void a_system_account_may_be_negative_but_has_no_alias() {
        var system = account("SYSTEM", "ARS", -500);

        assertThat(system).isNotNull();
        assertThatThrownBy(() -> jdbc.sql("UPDATE accounts SET alias = 'some.alias' WHERE id = ?")
                        .param(system)
                        .update())
                .hasMessageContaining("only_users_have_aliases");
    }

    private UUID refund(UUID of, UUID from, UUID to, long amount) {
        return tx.execute(status -> {
            var id = UUID.randomUUID();
            jdbc.sql("INSERT INTO ledger_transactions (id, kind, currency, description, posted_at, refund_of)"
                            + " VALUES (?, 'REFUND', 'ARS', '', ?, ?)")
                    .params(id, NOW, of)
                    .update();
            entry(id, from, -amount);
            entry(id, to, amount);
            return id;
        });
    }

    @Test
    void refunds_of_a_transfer_never_add_up_to_more_than_it_at_commit() {
        var transfer = balancedTransaction();
        refund(transfer, bruno, ana, 60);

        assertThat(refund(transfer, bruno, ana, 40)).isNotNull();
        assertThatThrownBy(() -> refund(transfer, bruno, ana, 1))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("more than the 100 it moved");
    }

    @Test
    void a_refund_moves_money_back_from_the_recipient_to_the_sender() {
        var transfer = balancedTransaction();

        assertThatThrownBy(() -> refund(transfer, ana, bruno, 10)).hasMessageContaining("must move money from");
    }

    @Test
    void only_a_refund_points_at_another_transaction_and_only_at_a_transfer() {
        var transfer = balancedTransaction();
        var aRefund = refund(transfer, bruno, ana, 10);

        assertThatThrownBy(() -> refund(aRefund, ana, bruno, 1)).hasMessageContaining("not a transfer");
        assertThatThrownBy(() -> jdbc.sql("INSERT INTO ledger_transactions (id, kind, currency, description,"
                                + " posted_at, refund_of) VALUES (?, 'TRANSFER', 'ARS', '', ?, ?)")
                        .params(UUID.randomUUID(), NOW, transfer)
                        .update())
                .hasMessageContaining("only_refunds_point_at_a_transaction");
    }
}
