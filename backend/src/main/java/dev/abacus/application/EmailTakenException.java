package dev.abacus.application;

/** The email is already registered. */
public final class EmailTakenException extends RequestRefusedException {

    public EmailTakenException() {
        super("An account with this email already exists");
    }

    @Override
    public String code() {
        return "email-taken";
    }
}
