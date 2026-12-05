package dev.abacus.application;

import dev.abacus.domain.Alias;
import dev.abacus.domain.Email;
import dev.abacus.domain.UserId;
import java.time.Instant;
import java.util.Optional;

/** Port: people who sign in, each with one wallet. */
public interface Users {

    boolean emailExists(Email email);

    /** @throws EmailTakenException if another request registered the email first */
    void create(UserRecord user, Instant createdAt);

    Optional<UserRecord> findByEmail(Email email);

    Optional<UserRecord> findById(UserId id);

    /** The owner of the wallet with this alias, for the confirmation step before sending. */
    Optional<Recipient> findRecipient(Alias alias);

    /** How many users whose email ends in {@code @emailDomain} were created at or after {@code since}. */
    long countCreatedSince(String emailDomain, Instant since);
}
