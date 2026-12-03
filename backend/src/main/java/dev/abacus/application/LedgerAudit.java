package dev.abacus.application;

import dev.abacus.domain.Money;
import dev.abacus.domain.Reconciliation.AccountFacts;
import java.util.List;

/** Port: the raw facts reconciliation compares (US-10, ADR-0008). */
public interface LedgerAudit {

    /** The sum of all ledger entries, one amount per currency that has entries. */
    List<Money> totalsPerCurrency();

    /** Every account with its stored balance, the sum of its entries and its latest balance_after. */
    List<AccountFacts> accounts();
}
