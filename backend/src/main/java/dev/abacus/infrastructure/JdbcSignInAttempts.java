package dev.abacus.infrastructure;

import dev.abacus.application.SignInAttempts;
import dev.abacus.domain.Email;
import dev.abacus.domain.SignInThrottle;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcSignInAttempts implements SignInAttempts {

    private final JdbcClient jdbc;

    JdbcSignInAttempts(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /**
     * Only the latest few failures can matter to the throttle, so at most that many are read,
     * newest first, stopping at the last success.
     */
    @Override
    public List<Instant> failuresSinceLastSuccess(Email email) {
        var newestFirst = jdbc.sql("""
                        SELECT attempted_at FROM sign_in_attempts
                         WHERE email = ?
                           AND id > coalesce((SELECT max(id) FROM sign_in_attempts WHERE email = ? AND succeeded), 0)
                         ORDER BY id DESC
                         LIMIT ?
                        """)
                .params(email.value(), email.value(), SignInThrottle.MAX_FAILURES)
                .query((rs, row) ->
                        rs.getObject("attempted_at", OffsetDateTime.class).toInstant())
                .list();
        return newestFirst.reversed();
    }

    @Override
    public void record(Email email, boolean succeeded, Instant at) {
        jdbc.sql("INSERT INTO sign_in_attempts (email, succeeded, attempted_at) VALUES (?, ?, ?)")
                .params(email.value(), succeeded, at.atOffset(ZoneOffset.UTC))
                .update();
    }
}
