package dev.abacus.domain;

/** Why a ledger transaction exists. */
public enum TransactionKind {
    /** Money entering a wallet from external funding (US-03). */
    TOP_UP,
    /** Money sent from one wallet to another (US-04). */
    TRANSFER,
    /** Money returned by the recipient of a transfer to its sender (US-09, ADR-0007). */
    REFUND
}
