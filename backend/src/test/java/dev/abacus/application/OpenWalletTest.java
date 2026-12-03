package dev.abacus.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.abacus.domain.Alias;
import dev.abacus.domain.Currency;
import dev.abacus.domain.Money;
import java.time.Instant;
import java.util.Random;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;

class OpenWalletTest {

    private final InMemoryStore store = new InMemoryStore();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-02T15:00:00Z"));

    @Test
    void opens_an_ars_wallet_with_zero_balance_and_a_three_word_alias() {
        var wallet = new OpenWallet(store, new SequentialIds(), new Random(1), clock).open();

        assertThat(wallet.balance()).isEqualTo(Money.zero(Currency.ARS));
        assertThat(wallet.alias().value()).matches("[a-z]+\\.[a-z]+\\.[a-z]+");
        assertThat(store.findWallet(wallet.id())).contains(wallet);
    }

    @Test
    void picks_another_alias_when_the_first_one_is_taken() {
        var taken = Alias.random(new Random(1));
        store.aliases.put(new SequentialIds().newAccountId(), taken);

        var wallet = new OpenWallet(store, new SequentialIds(), new Random(1), clock).open();

        assertThat(wallet.alias()).isNotEqualTo(taken);
    }

    @Test
    void gives_up_after_a_few_collisions_instead_of_looping_forever() {
        RandomGenerator alwaysFirstWord = () -> 0L;
        store.aliases.put(new SequentialIds().newAccountId(), Alias.random(alwaysFirstWord));
        var openWallet = new OpenWallet(store, new SequentialIds(), alwaysFirstWord, clock);

        assertThatThrownBy(openWallet::open).isInstanceOf(IllegalStateException.class);
    }
}
