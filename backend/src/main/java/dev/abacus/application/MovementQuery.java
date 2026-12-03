package dev.abacus.application;

import java.time.Instant;
import java.util.Optional;

/**
 * Which part of the history to read.
 *
 * @param before only movements older than this cursor (keyset pagination: stable while new
 *     movements arrive, unlike page numbers)
 * @param from inclusive lower bound on the posting time
 * @param to exclusive upper bound on the posting time
 */
public record MovementQuery(Optional<Long> before, Optional<Instant> from, Optional<Instant> to, int limit) {

    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 100;

    public MovementQuery {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("limit must be between 1 and " + MAX_LIMIT);
        }
    }
}
