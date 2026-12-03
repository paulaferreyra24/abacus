package dev.abacus.application;

/** The account or alias does not exist, or is not one the caller may see. */
public final class NotFoundException extends RequestRefusedException {

    public NotFoundException(String message) {
        super(message);
    }

    @Override
    public String code() {
        return "not-found";
    }
}
