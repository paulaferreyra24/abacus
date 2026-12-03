package dev.abacus.domain;

/** The amount is above a limit in {@link Limits}. */
public final class LimitExceededException extends DomainException {

    public LimitExceededException(String what, Money limit, Money requested) {
        super(what + " limit is " + limit + ", requested " + requested);
    }

    @Override
    public String code() {
        return "limit-exceeded";
    }
}
