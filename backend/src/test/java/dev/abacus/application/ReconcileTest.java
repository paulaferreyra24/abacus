package dev.abacus.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.abacus.domain.Account;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import dev.abacus.domain.UserId;
import java.time.Instant;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReconcileTest {

    private final InMemoryStore store = new InMemoryStore();
    private final SequentialIds ids = new SequentialIds();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-03T06:00:00Z"));
    private final MoveMoney moveMoney = new MoveMoney(store, store, store, store, store, ids, clock);
    private final Reconcile reconcile = new Reconcile(store, clock);
    private Wallet ana;

    private static Money ars(String amount) {
        return Money.parse(amount, Currency.ARS);
    }

    private static Caller operator(Wallet wallet) {
        return new Caller(new UserId(wallet.id().value()), wallet.id(), true);
    }

    @BeforeEach
    void some_movements() {
        var openWallet = new OpenWallet(store, ids, new Random(13), clock);
        ana = openWallet.open();
        var bruno = openWallet.open();
        var caller = new Caller(new UserId(ana.id().value()), ana.id());
        moveMoney.topUp(caller, ana.id(), ars("100.00"), new IdempotencyKey("k1"));
        moveMoney.send(caller, ana.id(), bruno.alias(), ars("40.00"), "", new IdempotencyKey("k2"));
    }

    @Test
    void books_that_add_up_report_no_discrepancies_and_when_it_ran() {
        var report = reconcile.run(operator(ana));

        assertThat(report.balanced()).isTrue();
        assertThat(report.accountsChecked()).isEqualTo(3);
        assertThat(report.ranAt()).isEqualTo(clock.instant());
    }

    @Test
    void a_stored_balance_that_drifted_from_the_ledger_is_reported() {
        var drifted = store.accounts.get(ana.id());
        store.accounts.put(ana.id(), new Account(drifted.id(), drifted.type(), ars("60.01")));

        var report = reconcile.run(operator(ana));

        assertThat(report.balanced()).isFalse();
        assertThat(report.discrepancies())
                .extracting(d -> d.code())
                .containsExactly("balance-mismatch", "last-entry-mismatch");
    }

    @Test
    void only_operators_can_run_it_on_demand() {
        var holder = new Caller(new UserId(ana.id().value()), ana.id());

        assertThatThrownBy(() -> reconcile.run(holder))
                .isInstanceOf(ForbiddenException.class)
                .hasMessage("Only operators can do this");
    }
}
