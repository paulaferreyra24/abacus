package dev.abacus.domain;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Comparator;
import java.util.Optional;

/**
 * When an email may not try to sign in (US-02 AC4, ADR-0006): when {@link #MAX_FAILURES}
 * failures happen within {@link #WINDOW}, the email is locked until {@link #LOCK} after the last
 * of them. Attempts made while locked are not recorded, so the lock cannot be extended by them.
 */
public final class SignInThrottle {

    public static final int MAX_FAILURES = 5;
    public static final Duration WINDOW = Duration.ofMinutes(15);
    public static final Duration LOCK = Duration.ofMinutes(15);

    private SignInThrottle() {}

    /**
     * @param failuresSinceLastSuccess failed attempts after the most recent successful sign-in
     * @return the instant the lock ends, if the email is locked at {@code now}
     */
    public static Optional<Instant> lockedUntil(Collection<Instant> failuresSinceLastSuccess, Instant now) {
        var past =
                failuresSinceLastSuccess.stream().filter(at -> !at.isAfter(now)).toList();
        var last = past.stream().max(Comparator.naturalOrder());
        if (last.isEmpty()) {
            return Optional.empty();
        }
        // The burst that ends with the last failure: was it MAX_FAILURES within WINDOW?
        var burstStart = last.get().minus(WINDOW);
        var inBurst = past.stream().filter(at -> at.isAfter(burstStart)).count();
        var until = last.get().plus(LOCK);
        return inBurst >= MAX_FAILURES && until.isAfter(now) ? Optional.of(until) : Optional.empty();
    }
}
