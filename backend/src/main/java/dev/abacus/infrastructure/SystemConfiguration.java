package dev.abacus.infrastructure;

import dev.abacus.application.IdGenerator;
import dev.abacus.domain.AccountId;
import dev.abacus.domain.TransactionId;
import dev.abacus.domain.UserId;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.UUID;
import java.util.random.RandomGenerator;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** The real clock, randomness and ids. Tests replace them with predictable ones. */
@Configuration(proxyBeanMethods = false)
class SystemConfiguration {

    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    /** Thread-safe; used for aliases, which are public names, not secrets. */
    @Bean
    RandomGenerator random() {
        return new SecureRandom();
    }

    @Bean
    IdGenerator ids() {
        return new IdGenerator() {
            @Override
            public AccountId newAccountId() {
                return new AccountId(UUID.randomUUID());
            }

            @Override
            public TransactionId newTransactionId() {
                return new TransactionId(UUID.randomUUID());
            }

            @Override
            public UserId newUserId() {
                return new UserId(UUID.randomUUID());
            }
        };
    }
}
