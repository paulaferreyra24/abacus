package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.Email;
import dev.abacus.domain.UserId;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/** Readable stand-ins for Argon2id and JWT, counting how often the hasher really runs. */
final class FakeAuth {

    private FakeAuth() {}

    static final class Hasher implements PasswordHasher {

        final AtomicInteger checks = new AtomicInteger();

        @Override
        public String hash(String password) {
            return "hashed:" + password;
        }

        @Override
        public boolean matches(String password, String hash) {
            checks.incrementAndGet();
            return hash.equals("hashed:" + password);
        }
    }

    static final class Tokens implements TokenIssuer {

        @Override
        public AccessToken issue(UserId user, AccountId wallet, boolean operator, Instant now) {
            var role = operator ? "-operator" : "";
            return new AccessToken("token-for-" + user + "-" + wallet + role, now.plus(Duration.ofHours(1)));
        }
    }

    /** Operators by email, as configuration would list them. */
    static final class OperatorList implements Operators {

        final Set<Email> emails = new HashSet<>();

        @Override
        public boolean isOperator(Email email) {
            return emails.contains(email);
        }
    }
}
