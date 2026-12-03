package dev.abacus.domain;

import java.util.Locale;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * A sign-in email, compared case-insensitively. The check is deliberately loose (something @
 * something with a dot): only sending a message would prove an address exists.
 */
public record Email(String value) {

    public static final int MAX_LENGTH = 254;
    private static final Pattern SHAPE = Pattern.compile("[^@\\s]+@[^@\\s]+\\.[^@\\s]+");

    public Email {
        Objects.requireNonNull(value, "value");
        value = value.strip().toLowerCase(Locale.ROOT);
        if (value.length() > MAX_LENGTH || !SHAPE.matcher(value).matches()) {
            throw new InvalidEmailException("'" + value + "' is not a valid email address");
        }
    }

    @Override
    public String toString() {
        return value;
    }
}
