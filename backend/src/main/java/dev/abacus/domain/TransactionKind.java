package dev.abacus.domain;

/** Why a ledger transaction exists. */
public enum TransactionKind {
    /** Money entering a wallet from external funding (US-03). */
    TOP_UP,
    /** Money sent from one wallet to another (US-04). */
    TRANSFER
}
