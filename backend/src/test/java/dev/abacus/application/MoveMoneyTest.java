package dev.abacus.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import dev.abacus.domain.InsufficientFundsException;
import dev.abacus.domain.Money;
import dev.abacus.domain.SameAccountException;
import dev.abacus.domain.TransactionKind;
import dev.abacus.domain.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

class MoveMoneyTest {

    private final InMemoryStore store = new InMemoryStore();
    private final SequentialIds ids = new SequentialIds();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-02T15:00:00Z"));
    private final MoveMoney moveMoney = new MoveMoney(store, store, store, store, ids, clock);
    private final OpenWallet openWallet = new OpenWallet(store, ids, new Random(3), clock);

    private Wallet ana;
    private Wallet bruno;

    private static Money ars(String amount) {
        return Money.parse(amount, Currency.ARS);
    }

    private static IdempotencyKey key(String value) {
        return new IdempotencyKey(value);
    }

    /** Each wallet's owner, as their token would prove. */
    private static Caller as(Wallet wallet) {
        return new Caller(new UserId(wallet.id().value()), wallet.id());
    }

    private Money balance(Wallet wallet) {
        return store.accounts.get(wallet.id()).balance();
    }

    @BeforeEach
    void two_wallets() {
        ana = openWallet.open();
        bruno = openWallet.open();
    }

    @Nested
    class TopUp {

        @Test
        void credits_the_wallet_from_external_funding() {
            var result = moveMoney.topUp(as(ana), ana.id(), ars("500.00"), key("t-1"));

            assertThat(result.replayed()).isFalse();
            assertThat(result.movement().kind()).isEqualTo(TransactionKind.TOP_UP);
            assertThat(result.movement().amount()).isEqualTo(ars("500.00"));
            assertThat(result.movement().balanceAfter()).isEqualTo(ars("500.00"));
            assertThat(result.movement().counterparty()).isEmpty();
            assertThat(store.accounts.get(InMemoryStore.FUNDING).balance()).isEqualTo(ars("-500.00"));
        }

        @Test
        void refuses_unknown_wallets_and_the_funding_account_itself() {
            var unknown = new AccountId(java.util.UUID.randomUUID());

            assertThatThrownBy(() -> moveMoney.topUp(
                            new Caller(new UserId(unknown.value()), unknown), unknown, ars("1.00"), key("t-1")))
                    .isInstanceOf(NotFoundException.class);
            assertThatThrownBy(() -> moveMoney.topUp(
                            new Caller(new UserId(InMemoryStore.FUNDING.value()), InMemoryStore.FUNDING),
                            InMemoryStore.FUNDING,
                            ars("1.00"),
                            key("t-2")))
                    .isInstanceOf(NotFoundException.class);
            assertThat(store.journal).isEmpty();
        }
    }

    @Nested
    class Send {

        @BeforeEach
        void ana_has_money() {
            moveMoney.topUp(as(ana), ana.id(), ars("100.00"), key("seed"));
        }

        @Test
        void moves_money_to_the_wallet_with_that_alias() {
            var result = moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("30.00"), "Lunch", key("s-1"));

            assertThat(result.movement().amount()).isEqualTo(ars("-30.00"));
            assertThat(result.movement().balanceAfter()).isEqualTo(ars("70.00"));
            assertThat(result.movement().counterparty()).contains(bruno.alias());
            assertThat(result.movement().description()).isEqualTo("Lunch");
            assertThat(balance(bruno)).isEqualTo(ars("30.00"));
        }

        @Test
        void locks_both_accounts_in_id_order_whoever_sends() {
            moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("1.00"), "", key("a"));
            moveMoney.send(as(bruno), bruno.id(), ana.alias(), ars("1.00"), "", key("b"));

            var sorted = List.of(ana.id(), bruno.id()).stream().sorted().toList();
            assertThat(store.lockCalls.subList(1, 3)).containsOnly(sorted);
        }

        @Test
        void refuses_an_unknown_alias_and_moves_nothing() {
            assertThatThrownBy(() ->
                            moveMoney.send(as(ana), ana.id(), new Alias("nobody.here"), ars("1.00"), "", key("s-1")))
                    .isInstanceOf(NotFoundException.class);
            assertThat(balance(ana)).isEqualTo(ars("100.00"));
        }

        @Test
        void refuses_sending_to_your_own_alias() {
            assertThatThrownBy(() -> moveMoney.send(as(ana), ana.id(), ana.alias(), ars("1.00"), "", key("s-1")))
                    .isInstanceOf(SameAccountException.class);
        }
    }

    @Nested
    class ExactlyOnce {

        @BeforeEach
        void ana_has_money() {
            moveMoney.topUp(as(ana), ana.id(), ars("100.00"), key("seed"));
        }

        @Test
        void a_retry_with_the_same_key_returns_the_original_and_moves_nothing() {
            var first = moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("30.00"), "Lunch", key("s-1"));
            clock.advance(java.time.Duration.ofMinutes(1));

            var retry = moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("30.00"), "Lunch", key("s-1"));

            assertThat(retry.replayed()).isTrue();
            assertThat(retry.movement()).isEqualTo(first.movement());
            assertThat(balance(ana)).isEqualTo(ars("70.00"));
            assertThat(store.journal).hasSize(2);
        }

        @Test
        void the_same_key_with_a_different_request_is_refused() {
            moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("30.00"), "Lunch", key("s-1"));

            assertThatThrownBy(
                            () -> moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("31.00"), "Lunch", key("s-1")))
                    .isInstanceOf(IdempotencyKeyReusedException.class);
            assertThatThrownBy(
                            () -> moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("30.00"), "Dinner", key("s-1")))
                    .isInstanceOf(IdempotencyKeyReusedException.class);
            assertThatThrownBy(() -> moveMoney.topUp(as(ana), ana.id(), ars("30.00"), key("s-1")))
                    .isInstanceOf(IdempotencyKeyReusedException.class);
            assertThat(balance(ana)).isEqualTo(ars("70.00"));
        }

        @Test
        void keys_belong_to_one_account() {
            moveMoney.topUp(as(bruno), bruno.id(), ars("10.00"), key("shared"));

            var result = moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("5.00"), "", key("shared"));

            assertThat(result.replayed()).isFalse();
            assertThat(balance(bruno)).isEqualTo(ars("15.00"));
        }

        @Test
        void a_refused_request_is_not_remembered_so_it_can_succeed_later() {
            assertThatThrownBy(() -> moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("150.00"), "", key("big")))
                    .isInstanceOf(InsufficientFundsException.class);
            moveMoney.topUp(as(ana), ana.id(), ars("50.00"), key("more"));

            var retry = moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("150.00"), "", key("big"));

            assertThat(retry.replayed()).isFalse();
            assertThat(balance(bruno)).isEqualTo(ars("150.00"));
        }

        @Test
        void a_retry_replays_even_if_the_recipient_alias_no_longer_exists() {
            var first = moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("30.00"), "", key("s-1"));
            store.aliases.put(bruno.id(), new Alias("renamed.later"));

            var retry = moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("30.00"), "", key("s-1"));

            assertThat(retry.replayed()).isTrue();
            assertThat(retry.movement().transaction())
                    .isEqualTo(first.movement().transaction());
        }

        @Test
        void surrounding_spaces_in_the_description_do_not_make_a_different_request() {
            moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("30.00"), "Lunch", key("s-1"));

            var retry = moveMoney.send(as(ana), ana.id(), bruno.alias(), ars("30.00"), " Lunch ", key("s-1"));

            assertThat(retry.replayed()).isTrue();
        }
    }

    @Test
    void nobody_moves_money_out_of_someone_elses_wallet() {
        moveMoney.topUp(as(ana), ana.id(), ars("100.00"), key("seed"));

        assertThatThrownBy(() -> moveMoney.send(as(bruno), ana.id(), bruno.alias(), ars("1.00"), "", key("steal")))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("No wallet with id " + ana.id());
        assertThatThrownBy(() -> moveMoney.topUp(as(bruno), ana.id(), ars("1.00"), key("t")))
                .isInstanceOf(NotFoundException.class);
        assertThat(balance(ana)).isEqualTo(ars("100.00"));
        assertThat(store.lockCalls).as("refused before touching any account").hasSize(1);
    }

    @Test
    void idempotency_keys_must_be_printable_and_short() {
        assertThatThrownBy(() -> key("")).isInstanceOf(InvalidIdempotencyKeyException.class);
        assertThatThrownBy(() -> key("has space")).isInstanceOf(InvalidIdempotencyKeyException.class);
        assertThatThrownBy(() -> key("x".repeat(IdempotencyKey.MAX_LENGTH + 1)))
                .isInstanceOf(InvalidIdempotencyKeyException.class);
        assertThat(key("4f9c2a7e-0b1d-4c8e-9f3a-2d6b8e1c5a90").value()).hasSize(36);
    }
}
