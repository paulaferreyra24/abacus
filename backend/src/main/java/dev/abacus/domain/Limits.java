package dev.abacus.domain;

import java.time.Duration;

/** Every limit the rules apply, in one place (CLAUDE.md §3). */
public final class Limits {

    /** Largest single top-up, in whole currency units: 1,000,000.00 (US-03 AC2). */
    static final long MAX_TOP_UP_UNITS = 1_000_000;

    /** Longest description of a movement, in characters (US-04 AC1). */
    public static final int MAX_DESCRIPTION_LENGTH = 140;

    /** How long after a transfer its recipient can refund it (US-09 AC4). */
    public static final Duration REFUND_WINDOW = Duration.ofDays(30);

    private Limits() {}

    public static Money maxTopUp(Currency currency) {
        return Money.of(Math.multiplyExact(MAX_TOP_UP_UNITS, unit(currency)), currency);
    }

    private static long unit(Currency currency) {
        long unit = 1;
        for (int i = 0; i < currency.scale(); i++) {
            unit *= 10;
        }
        return unit;
    }
}
