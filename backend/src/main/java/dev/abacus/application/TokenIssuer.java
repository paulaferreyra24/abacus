package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.UserId;
import java.time.Instant;

/** Port: signs access tokens. */
public interface TokenIssuer {

    AccessToken issue(UserId user, AccountId wallet, Instant now);

    record AccessToken(String value, Instant expiresAt) {

        @Override
        public String toString() {
            return "AccessToken[expiresAt=" + expiresAt + "]";
        }
    }
}
