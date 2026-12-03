package dev.abacus.infrastructure;

import dev.abacus.application.IdempotencyKey;
import dev.abacus.application.IdempotencyKeys;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.TransactionId;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JdbcIdempotencyKeys implements IdempotencyKeys {

    private final JdbcClient jdbc;

    JdbcIdempotencyKeys(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Optional<StoredKey> find(AccountId owner, IdempotencyKey key) {
        return jdbc.sql("SELECT request_hash, transaction_id FROM idempotency_keys WHERE account_id = ? AND key = ?")
                .params(owner.value(), key.value())
                .query((rs, row) -> new StoredKey(
                        rs.getString("request_hash"), new TransactionId(rs.getObject("transaction_id", UUID.class))))
                .optional();
    }

    @Override
    public void save(AccountId owner, IdempotencyKey key, String requestHash, TransactionId transaction, Instant at) {
        jdbc.sql("""
                        INSERT INTO idempotency_keys (account_id, key, request_hash, transaction_id, created_at)
                        VALUES (?, ?, ?, ?, ?)
                        """)
                .params(owner.value(), key.value(), requestHash, transaction.value(), at.atOffset(ZoneOffset.UTC))
                .update();
    }
}
