package dev.abacus.application;

/** Wrong email or password, deliberately not saying which (ADR-0006). */
public final class InvalidCredentialsException extends RequestRefusedException {

    public InvalidCredentialsException() {
        super("Email or password is incorrect");
    }

    @Override
    public String code() {
        return "invalid-credentials";
    }
}
