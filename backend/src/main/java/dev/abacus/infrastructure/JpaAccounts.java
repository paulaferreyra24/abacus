package dev.abacus.infrastructure;

import dev.abacus.application.Accounts;
import dev.abacus.application.AliasTakenException;
import dev.abacus.application.Wallet;
import dev.abacus.domain.Account;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class JpaAccounts implements Accounts {

    private final EntityManager em;
    private final JdbcClient jdbc;

    JpaAccounts(EntityManager em, JdbcClient jdbc) {
        this.em = em;
        this.jdbc = jdbc;
    }

    @Override
    public void create(Account account, Alias alias, Instant createdAt) {
        em.persist(new AccountEntity(account, alias.value(), createdAt));
        em.flush();
    }

    @Override
    public boolean aliasExists(Alias alias) {
        return findIdByAlias(alias).isPresent();
    }

    /** The unique index decides between two requests racing for the same alias. */
    @Override
    public void changeAlias(AccountId id, Alias alias) {
        try {
            jdbc.sql("UPDATE accounts SET alias = ? WHERE id = ? AND type = 'USER'")
                    .params(alias.value(), id.value())
                    .update();
        } catch (DuplicateKeyException taken) {
            throw new AliasTakenException();
        }
    }

    @Override
    public Optional<AccountId> findIdByAlias(Alias alias) {
        return jdbc.sql("SELECT id FROM accounts WHERE alias = ?")
                .param(alias.value())
                .query(UUID.class)
                .optional()
                .map(AccountId::new);
    }

    @Override
    public Optional<Wallet> findWallet(AccountId id) {
        return jdbc.sql("SELECT alias, balance, currency FROM accounts WHERE id = ? AND type = 'USER'")
                .param(id.value())
                .query((rs, row) -> new Wallet(
                        id,
                        new Alias(rs.getString("alias")),
                        Money.of(rs.getLong("balance"), Currency.valueOf(rs.getString("currency")))))
                .optional();
    }

    @Override
    public AccountId fundingAccount(Currency currency) {
        return jdbc.sql("SELECT id FROM accounts WHERE type = 'SYSTEM' AND currency = ?")
                .param(currency.code())
                .query(UUID.class)
                .optional()
                .map(AccountId::new)
                .orElseThrow(() -> new IllegalStateException("No funding account for " + currency));
    }

    /**
     * One statement, rows locked in ascending id order (ADR-0004). Each request has its own
     * persistence context and loads accounts here first, so the balances read are the locked ones.
     */
    @Override
    public Map<AccountId, Account> lock(Collection<AccountId> ids) {
        var uuids = ids.stream().map(AccountId::value).distinct().toList();
        var rows = em.createQuery("SELECT a FROM AccountEntity a WHERE a.id IN :ids ORDER BY a.id", AccountEntity.class)
                .setParameter("ids", uuids)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE)
                .getResultList();
        var locked = new LinkedHashMap<AccountId, Account>();
        for (var row : rows) {
            var account = row.toDomain();
            locked.put(account.id(), account);
        }
        return locked;
    }

    AccountEntity managed(AccountId id) {
        var entity = em.find(AccountEntity.class, id.value());
        if (entity == null) {
            throw new IllegalStateException("Account " + id + " vanished");
        }
        return entity;
    }
}
