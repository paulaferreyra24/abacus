package dev.abacus.application;

/** Another wallet already uses the alias. */
public final class AliasTakenException extends RequestRefusedException {

    public AliasTakenException() {
        super("This alias is already taken");
    }

    @Override
    public String code() {
        return "alias-taken";
    }
}
