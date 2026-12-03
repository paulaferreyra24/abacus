package dev.abacus.domain;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.random.RandomGenerator;
import java.util.regex.Pattern;

/**
 * The name people use to send money to a wallet, like {@code river.lamp.seven} (US-01).
 *
 * <p>6–30 characters: lowercase letters, digits and single dots, not at either end. Input is
 * lower-cased, so {@code River.Lamp} and {@code river.lamp} are the same alias.
 */
public record Alias(String value) {

    public static final int MIN_LENGTH = 6;
    public static final int MAX_LENGTH = 30;

    private static final Pattern SHAPE = Pattern.compile("[a-z0-9]+(\\.[a-z0-9]+)*");

    /** Short, unambiguous words: 97^3 ≈ 912,000 combinations. */
    private static final List<String> WORDS = List.of(
            "amber", "anchor", "apple", "arrow", "aspen", "atlas", "basil", "beacon", "berry", "birch", "bison",
            "bloom", "brick", "brook", "cactus", "candle", "canyon", "cedar", "cherry", "cloud", "clover", "comet",
            "copper", "coral", "cotton", "crane", "delta", "dune", "eagle", "echo", "ember", "falcon", "fern", "field",
            "flint", "forest", "fox", "frost", "garnet", "glade", "granite", "harbor", "hazel", "heron", "honey",
            "iris", "island", "ivory", "jade", "jasmine", "juniper", "kayak", "kiwi", "lagoon", "lamp", "lark", "lemon",
            "lily", "linen", "lotus", "maple", "marble", "meadow", "mint", "moon", "moss", "nectar", "north", "oak",
            "ocean", "olive", "onyx", "orbit", "otter", "panda", "pearl", "pepper", "pine", "planet", "plum", "prairie",
            "quartz", "rain", "raven", "reef", "river", "robin", "saffron", "sage", "sail", "silver", "sparrow",
            "spruce", "stone", "storm", "summit");

    public Alias {
        Objects.requireNonNull(value, "value");
        value = value.strip().toLowerCase(Locale.ROOT);
        if (value.length() < MIN_LENGTH || value.length() > MAX_LENGTH) {
            throw new InvalidAliasException(
                    "An alias has " + MIN_LENGTH + " to " + MAX_LENGTH + " characters, got " + value.length());
        }
        if (!SHAPE.matcher(value).matches()) {
            throw new InvalidAliasException(
                    "An alias uses letters, digits and single dots, and cannot start or end with a dot: '" + value
                            + "'");
        }
    }

    /** Three random words joined by dots. The caller retries if it is already taken. */
    public static Alias random(RandomGenerator random) {
        return new Alias(word(random) + "." + word(random) + "." + word(random));
    }

    static List<String> words() {
        return WORDS;
    }

    private static String word(RandomGenerator random) {
        return WORDS.get(random.nextInt(WORDS.size()));
    }

    @Override
    public String toString() {
        return value;
    }
}
