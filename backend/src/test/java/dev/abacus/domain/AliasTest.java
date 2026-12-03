package dev.abacus.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashSet;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class AliasTest {

    @ParameterizedTest
    @ValueSource(strings = {"river.lamp.seven", "paula24", "a.b.c.d.e1", "abcdef"})
    void accepts_letters_digits_and_single_dots(String value) {
        assertThat(new Alias(value).value()).isEqualTo(value);
    }

    @Test
    void is_case_insensitive_and_ignores_surrounding_spaces() {
        assertThat(new Alias("  River.Lamp ")).isEqualTo(new Alias("river.lamp"));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "abcde",
                "a234567890123456789012345678901",
                ".river.lamp",
                "river.lamp.",
                "river..lamp",
                "río.lamp",
                "river lamp",
                "river-lamp",
                "river_lamp"
            })
    void rejects_wrong_length_or_characters(String value) {
        assertThatThrownBy(() -> new Alias(value)).isInstanceOf(InvalidAliasException.class);
    }

    @Test
    void random_aliases_are_three_known_words_and_rarely_repeat() {
        var random = new Random(7);
        var seen = new HashSet<Alias>();

        for (int i = 0; i < 1_000; i++) {
            var alias = Alias.random(random);
            assertThat(alias.value().split("\\."))
                    .hasSize(3)
                    .allSatisfy(w -> assertThat(Alias.words()).contains(w));
            seen.add(alias);
        }

        assertThat(seen).hasSizeGreaterThan(990);
    }

    @Test
    void every_word_combination_fits_the_length_limit() {
        var longest = Alias.words().stream().mapToInt(String::length).max().orElseThrow();
        var shortest = Alias.words().stream().mapToInt(String::length).min().orElseThrow();

        assertThat(longest * 3 + 2).isLessThanOrEqualTo(Alias.MAX_LENGTH);
        assertThat(shortest * 3 + 2).isGreaterThanOrEqualTo(Alias.MIN_LENGTH);
    }
}
