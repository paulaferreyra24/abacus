package dev.abacus.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import dev.abacus.domain.UserId;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Random;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReadWalletTest {

    private static final Instant START = Instant.parse("2026-12-01T12:00:00Z");

    private final InMemoryStore store = new InMemoryStore();
    private final SequentialIds ids = new SequentialIds();
    private final MutableClock clock = new MutableClock(START);
    private final MoveMoney moveMoney = new MoveMoney(store, store, store, store, ids, clock);
    private final ReadWallet readWallet = new ReadWallet(store, store);
    private Wallet ana;
    private Wallet bruno;

    private static Money ars(String amount) {
        return Money.parse(amount, Currency.ARS);
    }

    private static Caller as(Wallet wallet) {
        return new Caller(new UserId(wallet.id().value()), wallet.id());
    }

    private static MovementQuery all(int limit) {
        return new MovementQuery(Optional.empty(), Optional.empty(), Optional.empty(), limit);
    }

    /** Five movements on Ana's wallet, one hour apart: +100, -10, -20, -30, +5. */
    @BeforeEach
    void history() {
        var openWallet = new OpenWallet(store, ids, new Random(5), clock);
        ana = openWallet.open();
        bruno = openWallet.open();
        moveMoney.topUp(as(ana), ana.id(), ars("100.00"), new IdempotencyKey("k0"));
        for (var amount : new String[] {"10.00", "20.00", "30.00"}) {
            clock.advance(Duration.ofHours(1));
            moveMoney.send(as(ana), ana.id(), bruno.alias(), ars(amount), "x", new IdempotencyKey("k" + amount));
        }
        clock.advance(Duration.ofHours(1));
        moveMoney.topUp(as(bruno), bruno.id(), ars("5.00"), new IdempotencyKey("b0"));
        moveMoney.send(as(bruno), bruno.id(), ana.alias(), ars("5.00"), "back", new IdempotencyKey("b1"));
    }

    @Test
    void shows_the_balance() {
        assertThat(readWallet.wallet(as(ana), ana.id()).balance()).isEqualTo(ars("45.00"));
    }

    @Test
    void lists_newest_first_with_signed_amounts_and_running_balance() {
        var page = readWallet.movements(as(ana), ana.id(), all(20));

        assertThat(page.items())
                .extracting(
                        m -> m.amount().toPlainString(), m -> m.balanceAfter().toPlainString())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("5.00", "45.00"),
                        org.assertj.core.groups.Tuple.tuple("-30.00", "40.00"),
                        org.assertj.core.groups.Tuple.tuple("-20.00", "70.00"),
                        org.assertj.core.groups.Tuple.tuple("-10.00", "90.00"),
                        org.assertj.core.groups.Tuple.tuple("100.00", "100.00"));
        assertThat(page.items().getFirst().counterparty()).contains(bruno.alias());
        assertThat(page.nextCursor()).isEmpty();
    }

    @Test
    void pages_with_a_cursor_without_gaps_or_repeats() {
        var first = readWallet.movements(as(ana), ana.id(), all(2));
        var second = readWallet.movements(
                as(ana), ana.id(), new MovementQuery(first.nextCursor(), Optional.empty(), Optional.empty(), 2));
        var third = readWallet.movements(
                as(ana), ana.id(), new MovementQuery(second.nextCursor(), Optional.empty(), Optional.empty(), 2));

        assertThat(first.items()).hasSize(2);
        assertThat(second.items()).hasSize(2);
        assertThat(third.items()).hasSize(1);
        assertThat(third.nextCursor()).isEmpty();
        assertThat(third.items().getFirst().amount()).isEqualTo(ars("100.00"));
    }

    @Test
    void filters_by_posting_time() {
        var from = START.plus(Duration.ofHours(1));
        var to = START.plus(Duration.ofHours(3));

        var page = readWallet.movements(
                as(ana), ana.id(), new MovementQuery(Optional.empty(), Optional.of(from), Optional.of(to), 20));

        assertThat(page.items()).extracting(m -> m.amount().toPlainString()).containsExactly("-20.00", "-10.00");
    }

    @Test
    void unknown_wallets_and_other_peoples_wallets_look_the_same() {
        var unknown = new AccountId(UUID.randomUUID());

        assertThatThrownBy(() -> readWallet.wallet(as(ana), unknown)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> readWallet.movements(as(ana), unknown, all(20)))
                .isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> readWallet.wallet(as(ana), bruno.id()))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("No wallet with id " + bruno.id());
        assertThatThrownBy(() -> readWallet.movements(as(ana), bruno.id(), all(20)))
                .isInstanceOf(NotFoundException.class);
    }
}
