package dev.abacus.application;

import dev.abacus.application.TokenIssuer.AccessToken;

/** What sign-up and sign-in return: who you are, your wallet and a token to prove it. */
public record Session(UserRecord user, Wallet wallet, AccessToken token) {}
