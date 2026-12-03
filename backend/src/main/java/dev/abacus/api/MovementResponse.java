package dev.abacus.api;

import dev.abacus.application.Movement;
import dev.abacus.domain.Alias;
import dev.abacus.domain.TransactionId;

/**
 * One line of history.
 *
 * @param amount signed: negative when money left the wallet
 * @param counterparty the other wallet's alias, or null for top-ups
 * @param refundOf for a refund, the id of the transfer it corrects; otherwise null
 */
record MovementResponse(
        String transactionId,
        String kind,
        String amount,
        String balanceAfter,
        String currency,
        String counterparty,
        String description,
        String postedAt,
        String refundOf) {

    static MovementResponse of(Movement movement) {
        return new MovementResponse(
                movement.transaction().toString(),
                movement.kind().name(),
                movement.amount().toPlainString(),
                movement.balanceAfter().toPlainString(),
                movement.amount().currency().code(),
                movement.counterparty().map(Alias::value).orElse(null),
                movement.description(),
                movement.postedAt().toString(),
                movement.refundOf().map(TransactionId::toString).orElse(null));
    }
}
