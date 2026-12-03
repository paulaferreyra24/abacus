package dev.abacus.application;

import dev.abacus.domain.Alias;
import dev.abacus.domain.Money;
import dev.abacus.domain.TransactionId;
import dev.abacus.domain.TransactionKind;
import java.time.Instant;
import java.util.Optional;

/**
 * One line of an account's history.
 *
 * @param amount signed from this account's point of view: negative when money left it
 * @param counterparty the other wallet's alias; empty for top-ups
 * @param cursor opaque position used to fetch the next page
 * @param refundOf for a refund, the transfer it corrects (ADR-0007)
 */
public record Movement(
        TransactionId transaction,
        TransactionKind kind,
        Money amount,
        Money balanceAfter,
        Optional<Alias> counterparty,
        String description,
        Instant postedAt,
        long cursor,
        Optional<TransactionId> refundOf) {}
