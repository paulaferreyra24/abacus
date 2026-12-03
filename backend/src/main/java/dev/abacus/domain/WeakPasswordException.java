package dev.abacus.domain;

/** A password that does not meet the PasswordPolicy. */
public final class WeakPasswordException extends DomainException {

    public WeakPasswordException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "weak-password";
    }
}
