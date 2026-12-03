package dev.abacus.domain;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * US-10: does the ledger still add up? Given facts read from one consistent snapshot, lists
 * every discrepancy, or none (ADR-0008).
 */
public final class Reconciliation {

    private Reconciliation() {}

    /**
     * What the ledger says about one account.
     *
     * @param entriesSum the sum of all its entries, zero if it has none
     * @param lastBalanceAfter the balance recorded with its latest entry; empty if it has none
     */
    public record AccountFacts(AccountId account, Money stored, Money entriesSum, Optional<Money> lastBalanceAfter) {

        public AccountFacts {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(stored, "stored");
            Objects.requireNonNull(entriesSum, "entriesSum");
            Objects.requireNonNull(lastBalanceAfter, "lastBalanceAfter");
        }
    }

    /** Something that should be impossible and was found anyway. */
    public sealed interface Discrepancy {

        /** Stable, kebab-case kind for the API. */
        String code();

        String detail();
    }

    /** All entries in one currency should sum to zero: money was created or destroyed. */
    public record CurrencyImbalance(Money sum) implements Discrepancy {

        @Override
        public String code() {
            return "currency-imbalance";
        }

        @Override
        public String detail() {
            return "Entries in " + sum.currency() + " sum to " + sum + " instead of zero";
        }
    }

    /** The stored balance is not the sum of the account's entries. */
    public record BalanceMismatch(AccountId account, Money stored, Money entriesSum) implements Discrepancy {

        @Override
        public String code() {
            return "balance-mismatch";
        }

        @Override
        public String detail() {
            return "Account " + account + " stores " + stored + " but its entries sum to " + entriesSum;
        }
    }

    /** The stored balance is not the balance recorded with the account's latest entry. */
    public record LastEntryMismatch(AccountId account, Money stored, Money lastBalanceAfter) implements Discrepancy {

        @Override
        public String code() {
            return "last-entry-mismatch";
        }

        @Override
        public String detail() {
            return "Account " + account + " stores " + stored + " but its latest entry left it at " + lastBalanceAfter;
        }
    }

    /**
     * @param ranAt when the facts were read
     * @param accountsChecked how many accounts were compared with their entries
     */
    public record Report(Instant ranAt, int accountsChecked, List<Discrepancy> discrepancies) {

        public Report {
            Objects.requireNonNull(ranAt, "ranAt");
            discrepancies = List.copyOf(discrepancies);
        }

        public boolean balanced() {
            return discrepancies.isEmpty();
        }
    }

    /**
     * @param totalsPerCurrency the sum of all entries, one per currency that has any
     * @param accounts every account, with or without entries
     */
    public static Report check(Collection<Money> totalsPerCurrency, Collection<AccountFacts> accounts, Instant now) {
        Objects.requireNonNull(now, "now");
        var found = new ArrayList<Discrepancy>();
        for (var total : totalsPerCurrency) {
            if (!total.isZero()) {
                found.add(new CurrencyImbalance(total));
            }
        }
        for (var facts : accounts) {
            if (!facts.stored().equals(facts.entriesSum())) {
                found.add(new BalanceMismatch(facts.account(), facts.stored(), facts.entriesSum()));
            }
            facts.lastBalanceAfter()
                    .filter(last -> !last.equals(facts.stored()))
                    .ifPresent(last -> found.add(new LastEntryMismatch(facts.account(), facts.stored(), last)));
        }
        return new Report(now, accounts.size(), found);
    }
}
