package dev.abacus.domain;

/** The account does not hold enough money. Nothing was moved. */
public final class InsufficientFundsException extends DomainException {

    private final transient AccountId account;

    public InsufficientFundsException(AccountId account, Money available, Money requested) {
        super("Insufficient funds: available " + available + ", requested " + requested);
        this.account = account;
    }

    public AccountId account() {
        return account;
    }

    @Override
    public String code() {
        return "insufficient-funds";
    }
}
