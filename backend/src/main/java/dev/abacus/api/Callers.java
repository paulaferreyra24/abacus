package dev.abacus.api;

import dev.abacus.application.Caller;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.UserId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.oauth2.jwt.Jwt;

/** Turns a verified access token into the application's {@link Caller}. */
final class Callers {

    /** Must match the claim the token issuer writes (infrastructure JwtTokens). */
    static final String WALLET_CLAIM = "wallet";

    /** Must match the roles the token issuer writes (ADR-0008). */
    static final String ROLES_CLAIM = "roles";

    static final String OPERATOR_ROLE = "operator";

    private Callers() {}

    static Caller from(Jwt jwt) {
        return new Caller(
                new UserId(UUID.fromString(jwt.getSubject())),
                new AccountId(UUID.fromString(jwt.getClaimAsString(WALLET_CLAIM))),
                Optional.ofNullable(jwt.getClaimAsStringList(ROLES_CLAIM))
                        .orElse(List.of())
                        .contains(OPERATOR_ROLE));
    }
}
