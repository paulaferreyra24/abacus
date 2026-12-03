package dev.abacus.domain;

/** Currencies the ledger can hold, with how many decimal places their minor unit has. */
public enum Currency {
    ARS(2),
    USD(2);

    private final int scale;

    Currency(int scale) {
        this.scale = scale;
    }

    /** Number of decimals: 2 means one unit is 100 minor units (cents). */
    public int scale() {
        return scale;
    }

    /** ISO 4217 code. */
    public String code() {
        return name();
    }
}
