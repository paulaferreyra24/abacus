package dev.abacus.application;

/** US-12: the server already opened as many demo wallets this hour as it allows. */
public final class DemoBusyException extends RequestRefusedException {

    public DemoBusyException() {
        super("Too many demo wallets were opened in the last hour. Try again later.");
    }

    @Override
    public String code() {
        return "demo-busy";
    }
}
