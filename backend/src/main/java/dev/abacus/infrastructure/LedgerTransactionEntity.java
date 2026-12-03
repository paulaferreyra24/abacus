package dev.abacus.infrastructure;

import dev.abacus.domain.LedgerTransaction;
import dev.abacus.domain.TransactionId;
import dev.abacus.domain.TransactionKind;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/** Row of {@code ledger_transactions}. Insert-only: the database rejects updates. */
@Entity
@Table(name = "ledger_transactions")
class LedgerTransactionEntity {

    @Id
    private UUID id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, updatable = false)
    private TransactionKind kind;

    @Column(nullable = false, updatable = false)
    private String currency;

    @Column(nullable = false, updatable = false)
    private String description;

    @Column(name = "posted_at", nullable = false, updatable = false)
    private Instant postedAt;

    @Column(name = "refund_of", updatable = false)
    private UUID refundOf;

    protected LedgerTransactionEntity() {}

    LedgerTransactionEntity(LedgerTransaction transaction) {
        this.id = transaction.id().value();
        this.kind = transaction.kind();
        this.currency = transaction.currency().code();
        this.description = transaction.description();
        this.postedAt = transaction.postedAt();
        this.refundOf = transaction.refundOf().map(TransactionId::value).orElse(null);
    }
}
