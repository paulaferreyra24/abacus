package dev.abacus.api;

import dev.abacus.application.Caller;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.UserId;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/** Turns a verified access token into the application's {@link Caller}. */
final class Callers {

    /** Must match the claim the token issuer writes (infrastructure JwtTokens). */
    static final String WALLET_CLAIM = "wallet";

    private Callers() {}

    static Caller from(Jwt jwt) {
        return new Caller(
                new UserId(UUID.fromString(jwt.getSubject())),
                new AccountId(UUID.fromString(jwt.getClaimAsString(WALLET_CLAIM))));
    }
}
