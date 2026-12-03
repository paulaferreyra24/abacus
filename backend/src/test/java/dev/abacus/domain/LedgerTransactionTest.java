package dev.abacus.domain;

import static dev.abacus.domain.Fixtures.NOW;
import static dev.abacus.domain.Fixtures.accountId;
import static dev.abacus.domain.Fixtures.ars;
import static dev.abacus.domain.Fixtures.transactionId;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class LedgerTransactionTest {

    private static LedgerTransaction transaction(List<Entry> entries) {
        return new LedgerTransaction(transactionId(), TransactionKind.TRANSFER, entries, "", NOW);
    }

    @Test
    void accepts_entries_that_sum_to_zero_across_several_accounts() {
        var a = accountId();
        var b = accountId();
        var c = accountId();

        var tx = transaction(
                List.of(new Entry(a, ars("-100.00")), new Entry(b, ars("60.00")), new Entry(c, ars("40.00"))));

        assertThat(tx.entries()).hasSize(3);
        assertThat(tx.currency()).isEqualTo(Currency.ARS);
        assertThat(tx.amountFor(b)).contains(ars("60.00"));
        assertThat(tx.amountFor(accountId())).isEmpty();
    }

    @Test
    void refuses_entries_that_do_not_sum_to_zero() {
        var entries = List.of(new Entry(accountId(), ars("-100.00")), new Entry(accountId(), ars("99.99")));

        assertThatThrownBy(() -> transaction(entries))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("sum to zero");
    }

    @Test
    void refuses_a_single_entry() {
        assertThatThrownBy(() -> transaction(List.of(new Entry(accountId(), ars("1.00")))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("at least two");
    }

    @Test
    void refuses_mixed_currencies_even_if_the_numbers_cancel_out() {
        var entries =
                List.of(new Entry(accountId(), ars("-1.00")), new Entry(accountId(), Money.of(100, Currency.USD)));

        assertThatThrownBy(() -> transaction(entries))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("All entries must be in ARS");
    }

    @Test
    void refuses_the_same_account_twice() {
        var a = accountId();
        var entries = List.of(new Entry(a, ars("-1.00")), new Entry(a, ars("1.00")));

        assertThatThrownBy(() -> transaction(entries))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("appears twice");
    }

    @Test
    void refuses_zero_entries() {
        assertThatThrownBy(() -> new Entry(accountId(), ars("0"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void keeps_its_own_copy_of_the_entries() {
        var entries =
                new ArrayList<>(List.of(new Entry(accountId(), ars("-1.00")), new Entry(accountId(), ars("1.00"))));
        var tx = transaction(entries);

        entries.clear();

        assertThat(tx.entries()).hasSize(2);
        assertThatThrownBy(() -> tx.entries().clear()).isInstanceOf(UnsupportedOperationException.class);
    }
}
