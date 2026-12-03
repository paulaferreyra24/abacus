package dev.abacus.application;

import dev.abacus.domain.Account;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Optional;

/** Port: where accounts live. */
public interface Accounts {

    /** Stores a new user wallet with its alias. */
    void create(Account account, Alias alias, Instant createdAt);

    boolean aliasExists(Alias alias);

    /** @throws AliasTakenException if another wallet took the alias first */
    void changeAlias(AccountId id, Alias alias);

    Optional<AccountId> findIdByAlias(Alias alias);

    /** A user wallet as its owner sees it; empty for unknown ids and for system accounts. */
    Optional<Wallet> findWallet(AccountId id);

    /** The system account money enters from on a top-up. */
    AccountId fundingAccount(Currency currency);

    /**
     * Locks the given accounts for the rest of the current transaction, always in ascending id
     * order so that two movements over the same accounts cannot deadlock (ADR-0004). Unknown ids
     * are absent from the result.
     */
    Map<AccountId, Account> lock(Collection<AccountId> ids);
}
