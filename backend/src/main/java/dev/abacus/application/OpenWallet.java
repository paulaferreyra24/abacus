package dev.abacus.application;

import dev.abacus.domain.Account;
import dev.abacus.domain.AccountType;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import java.time.Clock;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** US-01: a new ARS wallet with balance zero and a random free alias. */
@Service
public class OpenWallet {

    static final int ALIAS_ATTEMPTS = 5;

    private final Accounts accounts;
    private final IdGenerator ids;
    private final RandomGenerator random;
    private final Clock clock;

    public OpenWallet(Accounts accounts, IdGenerator ids, RandomGenerator random, Clock clock) {
        this.accounts = accounts;
        this.ids = ids;
        this.random = random;
        this.clock = clock;
    }

    @Transactional
    public Wallet open() {
        for (int attempt = 0; attempt < ALIAS_ATTEMPTS; attempt++) {
            var alias = Alias.random(random);
            if (!accounts.aliasExists(alias)) {
                var account = Account.open(ids.newAccountId(), AccountType.USER, Currency.ARS);
                accounts.create(account, alias, clock.instant());
                return new Wallet(account.id(), alias, account.balance());
            }
        }
        throw new IllegalStateException("No free alias after " + ALIAS_ATTEMPTS + " attempts");
    }
}
