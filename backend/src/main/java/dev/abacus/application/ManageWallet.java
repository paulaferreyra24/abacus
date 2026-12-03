package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.Alias;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** US-01 AC3 and US-02 AC5: change your alias, see who owns another one, see your profile. */
@Service
public class ManageWallet {

    private final Accounts accounts;
    private final Users users;

    public ManageWallet(Accounts accounts, Users users) {
        this.accounts = accounts;
        this.users = users;
    }

    @Transactional
    public Wallet changeAlias(Caller caller, AccountId wallet, String alias) {
        caller.requireOwns(wallet);
        var newAlias = new Alias(alias);
        var current = accounts.findWallet(wallet).orElseThrow(() -> ReadWallet.walletNotFound(wallet));
        if (current.alias().equals(newAlias)) {
            return current;
        }
        if (accounts.aliasExists(newAlias)) {
            throw new AliasTakenException();
        }
        accounts.changeAlias(wallet, newAlias);
        return new Wallet(wallet, newAlias, current.balance());
    }

    @Transactional(readOnly = true)
    public Recipient recipient(String alias) {
        var wanted = new Alias(alias);
        return users.findRecipient(wanted).orElseThrow(() -> new NotFoundException("No wallet with alias " + wanted));
    }

    @Transactional(readOnly = true)
    public Profile profile(Caller caller) {
        var user = users.findById(caller.user()).orElseThrow(() -> new NotFoundException("No such user"));
        var wallet = accounts.findWallet(user.wallet()).orElseThrow();
        return new Profile(user, wallet);
    }
}
