package dev.abacus.application;

import java.time.Instant;

/** Too many failed sign-ins for this email; try again after {@link #lockedUntil()}. */
public final class SignInLockedException extends RequestRefusedException {

    private final Instant lockedUntil;

    public SignInLockedException(Instant lockedUntil) {
        super("Too many failed sign-ins. Try again after " + lockedUntil);
        this.lockedUntil = lockedUntil;
    }

    public Instant lockedUntil() {
        return lockedUntil;
    }

    @Override
    public String code() {
        return "sign-in-locked";
    }
}
