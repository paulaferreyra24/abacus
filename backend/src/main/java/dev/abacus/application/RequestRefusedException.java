package dev.abacus.application;

/** A request refused outside the money rules: unknown resources, bad keys, failed sign-ins. */
public abstract sealed class RequestRefusedException extends RuntimeException
        permits NotFoundException,
                IdempotencyKeyReusedException,
                InvalidIdempotencyKeyException,
                EmailTakenException,
                AliasTakenException,
                InvalidCredentialsException,
                SignInLockedException,
                ForbiddenException,
                DemoBusyException {

    protected RequestRefusedException(String message) {
        super(message);
    }

    /** Stable, kebab-case reason for the API. */
    public abstract String code();
}
