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

    public Wallet wallet(AccountId id) {
        return accounts.findWallet(id).orElseThrow(() -> walletNotFound(id));
    }

    public MovementPage movements(AccountId id, MovementQuery query) {
        wallet(id);
        return movements.list(id, query);
    }

    static NotFoundException walletNotFound(AccountId id) {
        return new NotFoundException("No wallet with id " + id);
    }
}
