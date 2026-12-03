package dev.abacus.application;

import java.util.Objects;
import java.util.regex.Pattern;

/** The client's name for one intended movement (ADR-0005). */
public record IdempotencyKey(String value) {

    public static final int MAX_LENGTH = 100;
    private static final Pattern PRINTABLE_ASCII = Pattern.compile("[\\x21-\\x7E]+");

    public IdempotencyKey {
        Objects.requireNonNull(value, "value");
        if (value.length() > MAX_LENGTH || !PRINTABLE_ASCII.matcher(value).matches()) {
            throw new InvalidIdempotencyKeyException(
                    "Idempotency-Key must be 1 to " + MAX_LENGTH + " printable ASCII characters without spaces");
        }
    }
}
