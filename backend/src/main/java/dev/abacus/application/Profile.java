package dev.abacus.application;

/** The signed-in user and their wallet. */
public record Profile(UserRecord user, Wallet wallet) {}
