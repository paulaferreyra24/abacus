package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.UserId;
import java.time.Duration;
import java.time.Instant;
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
        public AccessToken issue(UserId user, AccountId wallet, Instant now) {
            return new AccessToken("token-for-" + user + "-" + wallet, now.plus(Duration.ofHours(1)));
        }
    }
}
