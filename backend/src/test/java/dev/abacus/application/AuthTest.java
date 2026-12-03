package dev.abacus.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.abacus.domain.Currency;
import dev.abacus.domain.Email;
import dev.abacus.domain.InvalidEmailException;
import dev.abacus.domain.InvalidNameException;
import dev.abacus.domain.Money;
import dev.abacus.domain.SignInThrottle;
import dev.abacus.domain.WeakPasswordException;
import java.time.Duration;
import java.time.Instant;
import java.util.Random;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/** US-01 and US-02: sign-up, sign-in and the throttle, with in-memory ports. */
class AuthTest {

    private static final String PASSWORD = "correct horse battery";

    private final InMemoryStore store = new InMemoryStore();
    private final SequentialIds ids = new SequentialIds();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-02T15:00:00Z"));
    private final FakeAuth.Hasher hasher = new FakeAuth.Hasher();
    private final FakeAuth.Tokens tokens = new FakeAuth.Tokens();
    private final FakeAuth.OperatorList operators = new FakeAuth.OperatorList();
    private final SignUp signUp =
            new SignUp(store, new OpenWallet(store, ids, new Random(9), clock), hasher, tokens, operators, ids, clock);
    private final SignIn signIn = new SignIn(store, store, store, hasher, tokens, operators, clock);

    private Session paula() {
        return signUp.signUp("Paula Ferreyra", "Paula@Example.com", PASSWORD);
    }

    @Nested
    class SigningUp {

        @Test
        void creates_the_user_an_empty_wallet_and_a_token() {
            var session = paula();

            assertThat(session.user().email()).isEqualTo(new Email("paula@example.com"));
            assertThat(session.user().name().value()).isEqualTo("Paula Ferreyra");
            assertThat(session.user().wallet()).isEqualTo(session.wallet().id());
            assertThat(session.wallet().balance()).isEqualTo(Money.zero(Currency.ARS));
            assertThat(session.token().value()).contains(session.user().id().toString());
        }

        @Test
        void never_stores_the_password_itself() {
            var session = paula();

            assertThat(session.user().passwordHash()).isNotEqualTo(PASSWORD).isEqualTo("hashed:" + PASSWORD);
            assertThat(session.user().toString()).doesNotContain(session.user().passwordHash());
        }

        @Test
        void refuses_an_email_already_registered_in_any_case() {
            paula();

            assertThatThrownBy(() -> signUp.signUp("Someone Else", "PAULA@example.com", PASSWORD))
                    .isInstanceOf(EmailTakenException.class);
        }

        @Test
        void validates_name_email_and_password_before_creating_anything() {
            assertThatThrownBy(() -> signUp.signUp("P", "paula@example.com", PASSWORD))
                    .isInstanceOf(InvalidNameException.class);
            assertThatThrownBy(() -> signUp.signUp("Paula", "not-an-email", PASSWORD))
                    .isInstanceOf(InvalidEmailException.class);
            assertThatThrownBy(() -> signUp.signUp("Paula", "paula@example.com", "short"))
                    .isInstanceOf(WeakPasswordException.class);
            assertThat(store.users).isEmpty();
            assertThat(store.aliases).isEmpty();
        }
    }

    @Nested
    class SigningIn {

        @Test
        void with_the_right_password_returns_the_wallet_and_a_token() {
            var registered = paula();

            var session = signIn.signIn("paula@example.com", PASSWORD);

            assertThat(session.user().id()).isEqualTo(registered.user().id());
            assertThat(session.wallet()).isEqualTo(registered.wallet());
            assertThat(session.token().expiresAt()).isAfter(clock.instant());
        }

        @Test
        void a_wrong_password_and_an_unknown_email_look_exactly_the_same() {
            paula();
            var checksBefore = hasher.checks.get();

            var wrongPassword = catchRefusal(() -> signIn.signIn("paula@example.com", "wrong password!"));
            var unknownEmail = catchRefusal(() -> signIn.signIn("nobody@example.com", PASSWORD));

            assertThat(wrongPassword).isInstanceOf(InvalidCredentialsException.class);
            assertThat(unknownEmail)
                    .isInstanceOf(InvalidCredentialsException.class)
                    .hasMessage(wrongPassword.getMessage());
            assertThat(hasher.checks.get() - checksBefore)
                    .as("both paid for one hash check")
                    .isEqualTo(2);
        }

        @Test
        void a_malformed_email_is_just_invalid_credentials() {
            assertThatThrownBy(() -> signIn.signIn("not an email", PASSWORD))
                    .isInstanceOf(InvalidCredentialsException.class);
        }

        @Test
        void records_every_attempt() {
            paula();

            catchRefusal(() -> signIn.signIn("paula@example.com", "wrong password!"));
            signIn.signIn("paula@example.com", PASSWORD);

            assertThat(store.attempts)
                    .extracting(InMemoryStore.Attempt::succeeded)
                    .containsExactly(false, true);
        }
    }

    @Nested
    class Throttling {

        private void failFiveTimes(String email) {
            for (int i = 0; i < SignInThrottle.MAX_FAILURES; i++) {
                catchRefusal(() -> signIn.signIn(email, "wrong password!"));
                clock.advance(Duration.ofMinutes(1));
            }
        }

        @Test
        void five_failures_lock_the_email_even_for_the_right_password() {
            paula();
            failFiveTimes("paula@example.com");

            assertThatThrownBy(() -> signIn.signIn("paula@example.com", PASSWORD))
                    .isInstanceOf(SignInLockedException.class);
        }

        @Test
        void the_lock_lifts_fifteen_minutes_after_the_last_failure() {
            paula();
            failFiveTimes("paula@example.com");
            clock.advance(SignInThrottle.LOCK);

            assertThat(signIn.signIn("paula@example.com", PASSWORD).user()).isNotNull();
        }

        @Test
        void attempts_while_locked_are_not_recorded_and_do_not_extend_the_lock() {
            paula();
            failFiveTimes("paula@example.com");
            var recorded = store.attempts.size();

            catchRefusal(() -> signIn.signIn("paula@example.com", "wrong password!"));

            assertThat(store.attempts).hasSize(recorded);
        }

        @Test
        void unknown_emails_are_locked_too_so_the_lock_reveals_nothing() {
            failFiveTimes("nobody@example.com");

            assertThatThrownBy(() -> signIn.signIn("nobody@example.com", PASSWORD))
                    .isInstanceOf(SignInLockedException.class);
        }

        @Test
        void a_successful_sign_in_resets_the_count() {
            paula();
            for (int i = 0; i < SignInThrottle.MAX_FAILURES - 1; i++) {
                catchRefusal(() -> signIn.signIn("paula@example.com", "wrong password!"));
            }
            signIn.signIn("paula@example.com", PASSWORD);
            catchRefusal(() -> signIn.signIn("paula@example.com", "wrong password!"));

            assertThat(signIn.signIn("paula@example.com", PASSWORD).user()).isNotNull();
        }
    }

    private static RuntimeException catchRefusal(Runnable action) {
        try {
            action.run();
        } catch (RuntimeException e) {
            return e;
        }
        throw new AssertionError("expected a refusal");
    }

    @Test
    void listed_emails_get_the_operator_role_in_their_token_and_others_do_not() {
        operators.emails.add(new Email("ops@example.com"));

        var operator = signUp.signUp("Ops Team", "OPS@example.com", PASSWORD);
        var holder = paula();
        var signedIn = signIn.signIn("ops@example.com", PASSWORD);

        assertThat(operator.token().value()).endsWith("-operator");
        assertThat(signedIn.token().value()).endsWith("-operator");
        assertThat(holder.token().value()).doesNotEndWith("-operator");
    }
}
