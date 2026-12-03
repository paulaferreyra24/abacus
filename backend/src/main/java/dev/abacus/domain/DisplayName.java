package dev.abacus.domain;

import java.util.Objects;

/** The name other people see before sending money to this wallet (US-02 AC5). */
public record DisplayName(String value) {

    public static final int MIN_LENGTH = 2;
    public static final int MAX_LENGTH = 60;

    public DisplayName {
        Objects.requireNonNull(value, "value");
        value = value.strip().replaceAll("\\s+", " ");
        if (value.length() < MIN_LENGTH || value.length() > MAX_LENGTH) {
            throw new InvalidNameException("A name has " + MIN_LENGTH + " to " + MAX_LENGTH + " characters");
        }
        if (value.chars().anyMatch(Character::isISOControl)) {
            throw new InvalidNameException("A name cannot contain control characters");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
