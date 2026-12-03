package dev.abacus.infrastructure;

import dev.abacus.application.TokenIssuer;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.UserId;
import java.time.Instant;
import java.util.List;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/**
 * Signs access tokens: {@code sub} is the user, {@code wallet} their wallet (ADR-0006), and
 * {@code roles} lists {@code operator} for operators (ADR-0008).
 */
@Component
class JwtTokens implements TokenIssuer {

    static final String ISSUER = "abacus";
    static final String WALLET_CLAIM = "wallet";
    static final String ROLES_CLAIM = "roles";
    static final String OPERATOR_ROLE = "operator";

    private final JwtEncoder encoder;
    private final JwtSettings settings;

    JwtTokens(JwtEncoder encoder, JwtSettings settings) {
        this.encoder = encoder;
        this.settings = settings;
    }

    @Override
    public AccessToken issue(UserId user, AccountId wallet, boolean operator, Instant now) {
        var expiresAt = now.plus(settings.ttl());
        var claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(user.toString())
                .claim(WALLET_CLAIM, wallet.toString())
                .claim(ROLES_CLAIM, operator ? List.of(OPERATOR_ROLE) : List.of())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        var token = encoder.encode(JwtEncoderParameters.from(header, claims));
        return new AccessToken(token.getTokenValue(), expiresAt);
    }
}
