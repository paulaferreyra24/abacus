package dev.abacus.application;

import dev.abacus.domain.Posting;

/** Port: writes a decided posting — transaction, entries and new balances — atomically. */
public interface LedgerWriter {

    void record(Posting posting);
}
