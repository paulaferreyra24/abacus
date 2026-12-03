package dev.abacus.application;

import dev.abacus.domain.AccountId;
import dev.abacus.domain.DisplayName;
import dev.abacus.domain.Email;
import dev.abacus.domain.UserId;

/** A stored user. {@code passwordHash} never leaves the application layer. */
public record UserRecord(UserId id, Email email, DisplayName name, String passwordHash, AccountId wallet) {

    @Override
    public String toString() {
        return "UserRecord[id=" + id + ", email=" + email + ", wallet=" + wallet + "]";
    }
}
