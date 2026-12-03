package dev.abacus.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

class SignInThrottleTest {

    private static final Instant NOW = Instant.parse("2026-12-02T15:00:00Z");

    private static List<Instant> failuresMinutesAgo(int... minutes) {
        return IntStream.of(minutes)
                .mapToObj(m -> NOW.minus(Duration.ofMinutes(m)))
                .toList();
    }

    @Test
    void four_failures_do_not_lock() {
        assertThat(SignInThrottle.lockedUntil(failuresMinutesAgo(1, 2, 3, 4), NOW))
                .isEmpty();
    }

    @Test
    void the_fifth_failure_within_fifteen_minutes_locks_for_fifteen_minutes_after_the_last_one() {
        var locked = SignInThrottle.lockedUntil(failuresMinutesAgo(1, 2, 3, 4, 10), NOW);

        assertThat(locked).contains(NOW.minus(Duration.ofMinutes(1)).plus(SignInThrottle.LOCK));
    }

    @Test
    void five_failures_spread_over_more_than_fifteen_minutes_do_not_lock() {
        assertThat(SignInThrottle.lockedUntil(failuresMinutesAgo(1, 2, 3, 4, 16), NOW))
                .isEmpty();
        assertThat(SignInThrottle.lockedUntil(failuresMinutesAgo(1, 2, 3, 4, 16, 20, 30), NOW))
                .isEmpty();
    }

    @Test
    void five_failures_within_fourteen_minutes_do_lock() {
        assertThat(SignInThrottle.lockedUntil(failuresMinutesAgo(1, 2, 3, 4, 15), NOW))
                .isPresent();
    }

    @Test
    void a_lock_from_an_old_burst_has_expired() {
        assertThat(SignInThrottle.lockedUntil(failuresMinutesAgo(20, 21, 22, 23, 24), NOW))
                .isEmpty();
    }

    @Test
    void the_lock_ends_fifteen_minutes_after_the_last_failure() {
        var failures = failuresMinutesAgo(0, 1, 2, 3, 4);
        var lastFailure = NOW;

        assertThat(SignInThrottle.lockedUntil(failures, lastFailure.plus(Duration.ofMinutes(14))))
                .isPresent();
        assertThat(SignInThrottle.lockedUntil(failures, lastFailure.plus(SignInThrottle.LOCK)))
                .isEmpty();
    }

    @Test
    void no_failures_no_lock() {
        assertThat(SignInThrottle.lockedUntil(List.of(), NOW)).isEmpty();
    }
}
