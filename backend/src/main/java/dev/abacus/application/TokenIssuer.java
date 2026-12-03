package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.UserId;
import java.time.Instant;

/** Port: signs access tokens. */
public interface TokenIssuer {

    /** @param operator whether the token grants the operator role (ADR-0008) */
    AccessToken issue(UserId user, AccountId wallet, boolean operator, Instant now);

    record AccessToken(String value, Instant expiresAt) {

        @Override
        public String toString() {
            return "AccessToken[expiresAt=" + expiresAt + "]";
        }
    }
}
