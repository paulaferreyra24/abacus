package dev.abacus.application;

/** The caller is signed in but their role does not allow this. */
public final class ForbiddenException extends RequestRefusedException {

    public ForbiddenException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "forbidden";
    }
}
