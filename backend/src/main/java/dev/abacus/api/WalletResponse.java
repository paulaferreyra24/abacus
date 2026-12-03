package dev.abacus.api;

import dev.abacus.application.Wallet;

/** Amounts are strings with exactly two decimals, never JSON numbers (ADR-0002). */
record WalletResponse(String id, String alias, String balance, String currency) {

    static WalletResponse of(Wallet wallet) {
        return new WalletResponse(
                wallet.id().toString(),
                wallet.alias().value(),
                wallet.balance().toPlainString(),
                wallet.balance().currency().code());
    }
}
