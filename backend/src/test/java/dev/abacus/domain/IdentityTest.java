package dev.abacus.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class IdentityTest {

    @Nested
    class Emails {

        @Test
        void are_compared_case_insensitively() {
            assertThat(new Email("  Paula@Example.COM ")).isEqualTo(new Email("paula@example.com"));
        }

        @ParameterizedTest
        @ValueSource(
                strings = {"", "paula", "paula@", "@example.com", "paula@example", "pa ula@example.com", "a@b@c.com"})
        void must_look_like_an_address(String value) {
            assertThatThrownBy(() -> new Email(value)).isInstanceOf(InvalidEmailException.class);
        }

        @Test
        void have_a_maximum_length() {
            var local = "a".repeat(250);

            assertThatThrownBy(() -> new Email(local + "@b.co")).isInstanceOf(InvalidEmailException.class);
        }
    }

    @Nested
    class Names {

        @Test
        void collapse_whitespace() {
            assertThat(new DisplayName("  Paula   Ferreyra ").value()).isEqualTo("Paula Ferreyra");
        }

        @ParameterizedTest
        @ValueSource(strings = {"", " ", "P", "Paula\u0000"})
        void reject_too_short_or_control_characters(String value) {
            assertThatThrownBy(() -> new DisplayName(value)).isInstanceOf(InvalidNameException.class);
        }

        @Test
        void reject_more_than_sixty_characters() {
            assertThat(new DisplayName("x".repeat(60)).value()).hasSize(60);
            assertThatThrownBy(() -> new DisplayName("x".repeat(61))).isInstanceOf(InvalidNameException.class);
        }
    }

    @Nested
    class Passwords {

        @Test
        void need_at_least_ten_characters() {
            assertThatThrownBy(() -> PasswordPolicy.check("123456789")).isInstanceOf(WeakPasswordException.class);
            assertThatNoException().isThrownBy(() -> PasswordPolicy.check("1234567890"));
        }

        @Test
        void have_a_maximum_length_to_keep_hashing_cheap() {
            assertThatNoException().isThrownBy(() -> PasswordPolicy.check("x".repeat(128)));
            assertThatThrownBy(() -> PasswordPolicy.check("x".repeat(129))).isInstanceOf(WeakPasswordException.class);
        }

        @Test
        void cannot_be_only_spaces_or_missing() {
            assertThatThrownBy(() -> PasswordPolicy.check(" ".repeat(12))).isInstanceOf(WeakPasswordException.class);
            assertThatThrownBy(() -> PasswordPolicy.check(null)).isInstanceOf(WeakPasswordException.class);
        }

        @Test
        void have_no_composition_rules() {
            assertThatNoException().isThrownBy(() -> PasswordPolicy.check("correct horse battery staple"));
        }
    }
}
