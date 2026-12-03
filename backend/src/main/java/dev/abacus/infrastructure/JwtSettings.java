package dev.abacus.infrastructure;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** {@code abacus.jwt.*} from application.properties or the environment. */
@ConfigurationProperties("abacus.jwt")
record JwtSettings(String secret, Duration ttl) {}
