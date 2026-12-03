package dev.abacus.application;

import dev.abacus.domain.Email;
import dev.abacus.domain.InvalidEmailException;
import dev.abacus.domain.PasswordPolicy;
import dev.abacus.domain.SignInThrottle;
import java.time.Clock;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-02: checks the throttle, then the password, records the attempt and issues a token.
 *
 * <p>A failed attempt must be remembered even though the request fails, so the transaction does
 * not roll back on {@link InvalidCredentialsException}: otherwise the lock could never trigger.
 */
@Service
public class SignIn {

    /** Unknown emails are checked against this, so they take as long as wrong passwords. */
    private final String dummyHash;

    private final Users users;
    private final Accounts accounts;
    private final SignInAttempts attempts;
    private final PasswordHasher hasher;
    private final TokenIssuer tokens;
    private final Operators operators;
    private final Clock clock;

    public SignIn(
            Users users,
            Accounts accounts,
            SignInAttempts attempts,
            PasswordHasher hasher,
            TokenIssuer tokens,
            Operators operators,
            Clock clock) {
        this.users = users;
        this.accounts = accounts;
        this.operators = operators;
        this.attempts = attempts;
        this.hasher = hasher;
        this.tokens = tokens;
        this.clock = clock;
        this.dummyHash = hasher.hash("timing-equaliser-not-a-real-password");
    }

    @Transactional(noRollbackFor = InvalidCredentialsException.class)
    public Session signIn(String email, String password) {
        var address = parse(email).orElseThrow(InvalidCredentialsException::new);
        var now = clock.instant();
        var locked = SignInThrottle.lockedUntil(attempts.failuresSinceLastSuccess(address), now);
        if (locked.isPresent()) {
            throw new SignInLockedException(locked.get());
        }

        var user = users.findByEmail(address);
        var plausible = password != null && password.length() <= PasswordPolicy.MAX_LENGTH;
        var hash = user.map(UserRecord::passwordHash).orElse(dummyHash);
        var valid = plausible && hasher.matches(password, hash) && user.isPresent();
        attempts.record(address, valid, now);
        if (!valid) {
            throw new InvalidCredentialsException();
        }

        var record = user.get();
        var wallet = accounts.findWallet(record.wallet()).orElseThrow();
        return new Session(
                record, wallet, tokens.issue(record.id(), record.wallet(), operators.isOperator(address), now));
    }

    private static Optional<Email> parse(String email) {
        try {
            return Optional.of(new Email(email == null ? "" : email));
        } catch (InvalidEmailException e) {
            return Optional.empty();
        }
    }
}
