package dev.abacus.application;

import dev.abacus.domain.AccountId;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** US-07: balance and history. */
@Service
@Transactional(readOnly = true)
public class ReadWallet {

    private final Accounts accounts;
    private final Movements movements;

    public ReadWallet(Accounts accounts, Movements movements) {
        this.accounts = accounts;
        this.movements = movements;
    }

    public Wallet wallet(Caller caller, AccountId id) {
        caller.requireOwns(id);
        return accounts.findWallet(id).orElseThrow(() -> walletNotFound(id));
    }

    public MovementPage movements(Caller caller, AccountId id, MovementQuery query) {
        wallet(caller, id);
        return movements.list(id, query);
    }

    static NotFoundException walletNotFound(AccountId id) {
        return new NotFoundException("No wallet with id " + id);
    }
}
