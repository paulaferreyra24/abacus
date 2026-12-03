package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Money;

/** A user's account as they see it. */
public record Wallet(AccountId id, Alias alias, Money balance) {}
