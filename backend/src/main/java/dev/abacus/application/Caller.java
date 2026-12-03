package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.UserId;
import java.util.Objects;

/**
 * Who is making the request, as proven by their access token (ADR-0006).
 *
 * @param operator whether the token carries the operator role (ADR-0008)
 */
public record Caller(UserId user, AccountId wallet, boolean operator) {

    public Caller {
        Objects.requireNonNull(user, "user");
        Objects.requireNonNull(wallet, "wallet");
    }

    /** An account holder without the operator role. */
    public Caller(UserId user, AccountId wallet) {
        this(user, wallet, false);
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

    public void requireOperator() {
        if (!operator) {
            throw new ForbiddenException("Only operators can do this");
        }
    }
}
