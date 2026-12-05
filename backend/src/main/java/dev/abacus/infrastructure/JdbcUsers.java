package dev.abacus.infrastructure;

import dev.abacus.application.EmailTakenException;
import dev.abacus.application.Recipient;
import dev.abacus.application.UserRecord;
import dev.abacus.application.Users;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.Alias;
import dev.abacus.domain.DisplayName;
import dev.abacus.domain.Email;
import dev.abacus.domain.UserId;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcUsers implements Users {

    private static final String COLUMNS = "id, email, name, password_hash, wallet_id";

    private final JdbcClient jdbc;

    JdbcUsers(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public boolean emailExists(Email email) {
        return findByEmail(email).isPresent();
    }

    /** The unique index decides between two sign-ups racing for the same email. */
    @Override
    public void create(UserRecord user, Instant createdAt) {
        try {
            jdbc.sql("INSERT INTO users (" + COLUMNS + ", created_at) VALUES (?, ?, ?, ?, ?, ?)")
                    .params(
                            user.id().value(),
                            user.email().value(),
                            user.name().value(),
                            user.passwordHash(),
                            user.wallet().value(),
                            createdAt.atOffset(ZoneOffset.UTC))
                    .update();
        } catch (DuplicateKeyException taken) {
            throw new EmailTakenException();
        }
    }

    @Override
    public long countCreatedSince(String emailDomain, Instant since) {
        return jdbc.sql("SELECT count(*) FROM users WHERE email LIKE ? AND created_at >= ?")
                .params("%@" + emailDomain, since.atOffset(ZoneOffset.UTC))
                .query(Long.class)
                .single();
    }

    @Override
    public Optional<UserRecord> findByEmail(Email email) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM users WHERE email = ?")
                .param(email.value())
                .query(JdbcUsers::user)
                .optional();
    }

    @Override
    public Optional<UserRecord> findById(UserId id) {
        return jdbc.sql("SELECT " + COLUMNS + " FROM users WHERE id = ?")
                .param(id.value())
                .query(JdbcUsers::user)
                .optional();
    }

    @Override
    public Optional<Recipient> findRecipient(Alias alias) {
        return jdbc.sql("SELECT u.name FROM users u JOIN accounts a ON a.id = u.wallet_id WHERE a.alias = ?")
                .param(alias.value())
                .query((rs, row) -> new Recipient(alias, new DisplayName(rs.getString("name"))))
                .optional();
    }

    private static UserRecord user(ResultSet rs, int row) throws SQLException {
        return new UserRecord(
                new UserId(rs.getObject("id", UUID.class)),
                new Email(rs.getString("email")),
                new DisplayName(rs.getString("name")),
                rs.getString("password_hash"),
                new AccountId(rs.getObject("wallet_id", UUID.class)));
    }
}
