package dev.abacus;

import static org.assertj.core.api.Assertions.assertThat;

import dev.abacus.application.Caller;
import dev.abacus.application.IdempotencyKey;
import dev.abacus.application.MoveMoney;
import dev.abacus.application.MovementResult;
import dev.abacus.application.OpenWallet;
import dev.abacus.application.ReadWallet;
import dev.abacus.application.Wallet;
import dev.abacus.domain.Currency;
import dev.abacus.domain.InsufficientFundsException;
import dev.abacus.domain.Money;
import dev.abacus.domain.RefundExceedsTransferException;
import dev.abacus.domain.UserId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.simple.JdbcClient;

/**
 * US-05, US-06 and US-09 under real contention: many threads, one PostgreSQL. All tasks wait on a
 * latch and start together, so they really do race for the same rows.
 */
@IntegrationTest
class ConcurrencyIT {

    private static final int THREADS = 32;

    @Autowired
    OpenWallet openWallet;

    @Autowired
    MoveMoney moveMoney;

    @Autowired
    ReadWallet readWallet;

    @Autowired
    JdbcClient jdbc;

    @AfterEach
    void the_books_still_balance() {
        assertThat(jdbc.sql("SELECT coalesce(sum(balance), 0) FROM accounts")
                        .query(Long.class)
                        .single())
                .as("sum of all balances, system accounts included")
                .isZero();
        assertThat(jdbc.sql("""
                        SELECT count(*) FROM accounts a
                         WHERE a.balance <> (SELECT coalesce(sum(amount), 0) FROM ledger_entries e WHERE e.account_id = a.id)
                        """).query(Long.class).single())
                .as("accounts whose stored balance differs from the sum of their entries")
                .isZero();
        assertThat(jdbc.sql("SELECT count(*) FROM accounts WHERE type = 'USER' AND balance < 0")
                        .query(Long.class)
                        .single())
                .isZero();
    }

    private static Money ars(String amount) {
        return Money.parse(amount, Currency.ARS);
    }

    private static IdempotencyKey newKey() {
        return new IdempotencyKey(UUID.randomUUID().toString());
    }

    /** The use cases are called directly here, as the wallet's owner. */
    private static Caller as(Wallet wallet) {
        return new Caller(new UserId(wallet.id().value()), wallet.id());
    }

    private Wallet funded(String amount) {
        var wallet = openWallet.open();
        moveMoney.topUp(as(wallet), wallet.id(), ars(amount), newKey());
        return wallet;
    }

    private Money balance(Wallet wallet) {
        return readWallet.wallet(as(wallet), wallet.id()).balance();
    }

    /** Runs every task at the same moment and returns their outcomes, successes and failures. */
    private static <T> List<Future<T>> race(List<Callable<T>> tasks) throws InterruptedException {
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(THREADS)) {
            var futures = new ArrayList<Future<T>>();
            for (var task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            pool.shutdown();
            assertThat(pool.awaitTermination(60, TimeUnit.SECONDS))
                    .as("finished without hanging")
                    .isTrue();
            return futures;
        }
    }

    private static Throwable failure(Future<?> future) {
        try {
            future.get();
            return null;
        } catch (ExecutionException e) {
            return e.getCause();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Test
    void two_hundred_simultaneous_transfers_never_overdraw_the_account() throws Exception {
        var ana = funded("50.00");
        var recipients = List.of(openWallet.open(), openWallet.open(), openWallet.open());
        var tasks = new ArrayList<Callable<MovementResult>>();
        for (int i = 0; i < 200; i++) {
            var to = recipients.get(i % recipients.size()).alias();
            tasks.add(() -> moveMoney.send(as(ana), ana.id(), to, ars("1.00"), "", newKey()));
        }

        var outcomes = race(tasks);

        var failures = outcomes.stream().map(ConcurrencyIT::failure).toList();
        assertThat(failures.stream().filter(f -> f == null).count())
                .as("exactly the transfers the balance could pay for")
                .isEqualTo(50);
        assertThat(failures.stream().filter(f -> f != null))
                .as("every other one was refused for funds, nothing else")
                .allSatisfy(f -> assertThat(f).isInstanceOf(InsufficientFundsException.class));
        assertThat(balance(ana)).isEqualTo(ars("0.00"));
        assertThat(recipients.stream().map(this::balance).reduce(Money.zero(Currency.ARS), Money::plus))
                .isEqualTo(ars("50.00"));
    }

    @Test
    void opposite_transfers_between_two_wallets_do_not_deadlock() throws Exception {
        var ana = funded("1000.00");
        var bruno = funded("1000.00");
        var tasks = new ArrayList<Callable<MovementResult>>();
        for (int i = 0; i < 100; i++) {
            tasks.add(() -> moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("3.00"), "", newKey()));
            tasks.add(() -> moveMoney.send(as(bruno), bruno.id(), ana.alias(), ars("3.00"), "", newKey()));
        }

        var outcomes = race(tasks);

        assertThat(outcomes).allSatisfy(f -> assertThat(failure(f)).isNull());
        assertThat(balance(ana)).isEqualTo(ars("1000.00"));
        assertThat(balance(bruno)).isEqualTo(ars("1000.00"));
    }

    @Test
    void the_same_key_sent_twenty_times_at_once_moves_money_once() throws Exception {
        var ana = funded("100.00");
        var bruno = openWallet.open();
        var key = newKey();
        var tasks = new ArrayList<Callable<MovementResult>>();
        for (int i = 0; i < 20; i++) {
            tasks.add(() -> moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("10.00"), "once", key));
        }

        var results = race(tasks).stream()
                .map(f -> {
                    assertThat(failure(f)).isNull();
                    return f.resultNow();
                })
                .toList();

        assertThat(results.stream().filter(r -> !r.replayed())).hasSize(1);
        assertThat(results.stream().map(r -> r.movement().transaction()).distinct())
                .hasSize(1);
        assertThat(balance(ana)).isEqualTo(ars("90.00"));
        assertThat(balance(bruno)).isEqualTo(ars("10.00"));
    }

    @Test
    void thirty_simultaneous_refunds_never_return_more_than_the_transfer() throws Exception {
        var ana = funded("100.00");
        // Bruno can afford every refund, so only the refund rule can stop the extra ones.
        var bruno = funded("100.00");
        var transfer = moveMoney
                .send(as(ana), ana.id(), bruno.alias(), ars("50.00"), "Pizza", newKey())
                .movement()
                .transaction();
        var tasks = new ArrayList<Callable<MovementResult>>();
        for (int i = 0; i < 30; i++) {
            tasks.add(() -> moveMoney.refund(as(bruno), bruno.id(), transfer, ars("5.00"), "", newKey()));
        }

        var failures = race(tasks).stream().map(ConcurrencyIT::failure).toList();

        assertThat(failures.stream().filter(f -> f == null).count())
                .as("exactly the refunds the transfer covers")
                .isEqualTo(10);
        assertThat(failures.stream().filter(f -> f != null))
                .as("every other one was refused for exceeding the transfer, nothing else")
                .allSatisfy(f -> assertThat(f).isInstanceOf(RefundExceedsTransferException.class));
        assertThat(balance(ana)).isEqualTo(ars("100.00"));
        assertThat(balance(bruno)).isEqualTo(ars("100.00"));
    }
}
