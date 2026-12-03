package dev.abacus.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.abacus.domain.Alias;
import dev.abacus.domain.InvalidAliasException;
import java.time.Instant;
import java.util.Random;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ManageWalletTest {

    private final InMemoryStore store = new InMemoryStore();
    private final SequentialIds ids = new SequentialIds();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-02T15:00:00Z"));
    private final SignUp signUp = new SignUp(
            store,
            new OpenWallet(store, ids, new Random(11), clock),
            new FakeAuth.Hasher(),
            new FakeAuth.Tokens(),
            new FakeAuth.OperatorList(),
            ids,
            clock);
    private final ManageWallet manage = new ManageWallet(store, store);

    private Session ana;
    private Session bruno;

    private static Caller as(Session session) {
        return new Caller(session.user().id(), session.wallet().id());
    }

    @BeforeEach
    void two_users() {
        ana = signUp.signUp("Ana Gómez", "ana@example.com", "ana-password-1");
        bruno = signUp.signUp("Bruno Díaz", "bruno@example.com", "bruno-password-1");
    }

    @Test
    void changes_the_alias_to_a_free_one() {
        var wallet = manage.changeAlias(as(ana), ana.wallet().id(), "Ana.Gomez");

        assertThat(wallet.alias()).isEqualTo(new Alias("ana.gomez"));
        assertThat(store.findIdByAlias(new Alias("ana.gomez")))
                .contains(ana.wallet().id());
        assertThat(store.findIdByAlias(ana.wallet().alias())).isEmpty();
    }

    @Test
    void keeping_the_same_alias_is_fine() {
        var wallet = manage.changeAlias(
                as(ana), ana.wallet().id(), ana.wallet().alias().value());

        assertThat(wallet.alias()).isEqualTo(ana.wallet().alias());
    }

    @Test
    void refuses_an_alias_someone_else_has() {
        assertThatThrownBy(() -> manage.changeAlias(
                        as(ana), ana.wallet().id(), bruno.wallet().alias().value()))
                .isInstanceOf(AliasTakenException.class);
    }

    @Test
    void refuses_a_malformed_alias() {
        assertThatThrownBy(() -> manage.changeAlias(as(ana), ana.wallet().id(), "no"))
                .isInstanceOf(InvalidAliasException.class);
    }

    @Test
    void only_the_owner_can_change_it() {
        assertThatThrownBy(() -> manage.changeAlias(as(bruno), ana.wallet().id(), "taken.over"))
                .isInstanceOf(NotFoundException.class);
        assertThat(store.findIdByAlias(new Alias("taken.over"))).isEmpty();
    }

    @Test
    void shows_whose_wallet_an_alias_is_before_sending() {
        var recipient = manage.recipient(bruno.wallet().alias().value());

        assertThat(recipient.name().value()).isEqualTo("Bruno Díaz");
        assertThatThrownBy(() -> manage.recipient("nobody.here")).isInstanceOf(NotFoundException.class);
    }

    @Test
    void returns_the_callers_profile() {
        var profile = manage.profile(as(ana));

        assertThat(profile.user().email().value()).isEqualTo("ana@example.com");
        assertThat(profile.wallet()).isEqualTo(ana.wallet());
    }
}
