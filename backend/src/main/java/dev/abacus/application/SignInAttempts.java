package dev.abacus.application;

import dev.abacus.domain.Email;
import java.time.Instant;
import java.util.List;

/** Port: the record of sign-in attempts the throttle decides from. */
public interface SignInAttempts {

    /** Failed attempts after the most recent successful one, oldest first. */
    List<Instant> failuresSinceLastSuccess(Email email);

    void record(Email email, boolean succeeded, Instant at);
}
