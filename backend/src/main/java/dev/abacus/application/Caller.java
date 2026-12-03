package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.UserId;
import java.util.Objects;

/** Who is making the request, as proven by their access token (ADR-0006). */
public record Caller(UserId user, AccountId wallet) {

    public Caller {
        Objects.requireNonNull(user, "user");
        Objects.requireNonNull(wallet, "wallet");
    }

    /**
     * Refuses any wallet but the caller's with the same answer as a wallet that does not exist,
     * so that ids of other people's wallets cannot be probed.
     */
    public void requireOwns(AccountId other) {
        if (!wallet.equals(other)) {
            throw ReadWallet.walletNotFound(other);
        }
    }
}
