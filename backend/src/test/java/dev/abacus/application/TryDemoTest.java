package dev.abacus.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import java.time.Duration;
import java.time.Instant;
import java.util.Random;
import org.junit.jupiter.api.Test;

/** US-12: a demo wallet per visitor, made with the ordinary use cases. */
class TryDemoTest {

    private final InMemoryStore store = new InMemoryStore();
    private final SequentialIds ids = new SequentialIds();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-05T15:00:00Z"));
    private final SignUp signUp = new SignUp(
            store,
            new OpenWallet(store, ids, new Random(7), clock),
            new FakeAuth.Hasher(),
            new FakeAuth.Tokens(),
            new FakeAuth.OperatorList(),
            ids,
            clock);
    private final MoveMoney moveMoney = new MoveMoney(store, store, store, store, store, ids, clock);

    private TryDemo demo(int perHour) {
        return new TryDemo(signUp, moveMoney, store, store, clock, perHour);
    }

    private static Money ars(String amount) {
        return Money.parse(amount, Currency.ARS);
    }

    @Test
    void gives_the_visitor_a_wallet_with_money_and_a_history() {
        var session = demo(60).start();

        // 5000.00 topped up + 1250.00 from Lucía - 320.50 to Martín + 75.00 from him - 18.90 at the café
        assertThat(session.wallet().balance()).isEqualTo(ars("5985.60"));
        var day = Duration.ofDays(1);
        var history = store.between(
                session.wallet().id(),
                clock.instant().minus(day),
                clock.instant().plus(day));
        assertThat(history).hasSize(5);
        assertThat(session.token().value()).contains(session.user().id().toString());
        assertThat(session.user().email().value()).endsWith("@" + TryDemo.EMAIL_DOMAIN);
    }

    @Test
    void gives_every_visitor_their_own_wallet_and_makes_the_other_people_once() {
        var first = demo(60).start();
        var second = demo(60).start();

        assertThat(second.wallet().id()).isNotEqualTo(first.wallet().id());
        assertThat(second.wallet().balance()).isEqualTo(first.wallet().balance());
        assertThat(store.users).hasSize(2 + 3);
    }

    @Test
    void keeps_the_books_balanced() {
        demo(60).start();
        demo(60).start();

        assertThat(store.totalsPerCurrency())
                .allSatisfy(total -> assertThat(total.isZero()).isTrue());
    }

    @Test
    void stops_at_the_hourly_cap_and_allows_more_an_hour_later() {
        var demo = demo(5);
        demo.start(); // the visitor and the three other people: 4 demo users
        demo.start(); // 5

        assertThatThrownBy(demo::start).isInstanceOf(DemoBusyException.class);
        var users = store.users.size();
        assertThat(users).isEqualTo(5);

        clock.advance(Duration.ofMinutes(61));
        demo.start();
        assertThat(store.users).hasSize(6);
    }
}
