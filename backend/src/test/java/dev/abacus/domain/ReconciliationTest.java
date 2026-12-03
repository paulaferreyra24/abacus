package dev.abacus.domain;

import static dev.abacus.domain.Fixtures.NOW;
import static dev.abacus.domain.Fixtures.accountId;
import static dev.abacus.domain.Fixtures.ars;
import static org.assertj.core.api.Assertions.assertThat;

import dev.abacus.domain.Reconciliation.AccountFacts;
import dev.abacus.domain.Reconciliation.BalanceMismatch;
import dev.abacus.domain.Reconciliation.CurrencyImbalance;
import dev.abacus.domain.Reconciliation.LastEntryMismatch;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class ReconciliationTest {

    private static AccountFacts facts(String stored, String entriesSum, String last) {
        return new AccountFacts(
                accountId(),
                ars(stored),
                ars(entriesSum),
                Optional.ofNullable(last).map(Fixtures::ars));
    }

    @Test
    void books_that_add_up_have_no_discrepancies() {
        var accounts = List.of(
                facts("-150.00", "-150.00", "-150.00"), facts("150.00", "150.00", "150.00"), facts("0", "0", null));

        var report = Reconciliation.check(List.of(ars("0")), accounts, NOW);

        assertThat(report.balanced()).isTrue();
        assertThat(report.discrepancies()).isEmpty();
        assertThat(report.accountsChecked()).isEqualTo(3);
        assertThat(report.ranAt()).isEqualTo(NOW);
    }

    @Test
    void lists_every_discrepancy_it_finds() {
        var drifted = facts("100.01", "100.00", "100.00");
        var noEntries = facts("5.00", "0", null);

        var report = Reconciliation.check(List.of(ars("0.01")), List.of(drifted, noEntries), NOW);

        assertThat(report.balanced()).isFalse();
        assertThat(report.discrepancies())
                .containsExactly(
                        new CurrencyImbalance(ars("0.01")),
                        new BalanceMismatch(drifted.account(), ars("100.01"), ars("100.00")),
                        new LastEntryMismatch(drifted.account(), ars("100.01"), ars("100.00")),
                        new BalanceMismatch(noEntries.account(), ars("5.00"), ars("0")));
        assertThat(report.discrepancies().getFirst().detail())
                .isEqualTo("Entries in ARS sum to 0.01 ARS instead of zero");
    }

    @Test
    void a_wrong_balance_after_on_the_latest_entry_is_reported_on_its_own() {
        var account = facts("40.00", "40.00", "39.00");

        var report = Reconciliation.check(List.of(), List.of(account), NOW);

        assertThat(report.discrepancies())
                .extracting(Reconciliation.Discrepancy::code)
                .containsExactly("last-entry-mismatch");
    }
}
