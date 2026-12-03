package dev.abacus.domain;

/**
 * A request the rules refuse. Each subtype has a stable {@link #code()} that the API turns into
 * a problem type, so clients can react to the reason without parsing the message.
 *
 * <p>Sealed: the set of reasons is part of the API contract and must be handled exhaustively.
 */
public abstract sealed class DomainException extends RuntimeException
        permits InvalidAmountException,
                CurrencyMismatchException,
                InsufficientFundsException,
                SameAccountException,
                LimitExceededException,
                InvalidDescriptionException,
                InvalidAliasException,
                InvalidEmailException,
                WeakPasswordException,
                InvalidNameException,
                NotRefundableException,
                RefundExceedsTransferException,
                RefundWindowClosedException,
                InvalidPeriodException {

    protected DomainException(String message) {
        super(message);
    }

    /** Stable, kebab-case reason, e.g. {@code insufficient-funds}. */
    public abstract String code();
}
