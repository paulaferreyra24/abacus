package dev.abacus.domain;

/** A transfer from an account to itself. */
public final class SameAccountException extends DomainException {

    public SameAccountException() {
        super("Cannot transfer money to the same account");
    }

    @Override
    public String code() {
        return "same-account";
    }
}
