package dev.abacus.application;

import dev.abacus.domain.Email;

/** Port: who may run operator tasks such as reconciliation (ADR-0008). */
public interface Operators {

    boolean isOperator(Email email);
}
