package dev.abacus.domain;

/**
 * What a new password must meet (US-02 AC1). Length over complexity rules, as NIST SP 800-63B
 * recommends: composition rules make passwords harder to remember, not harder to guess.
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 10;
    /** Argon2 has no input limit, but an unbounded one invites slow-hash denial of service. */
    public static final int MAX_LENGTH = 128;

    private PasswordPolicy() {}

    public static void check(String password) {
        if (password == null || password.length() < MIN_LENGTH) {
            throw new WeakPasswordException("A password has at least " + MIN_LENGTH + " characters");
        }
        if (password.length() > MAX_LENGTH) {
            throw new WeakPasswordException("A password has at most " + MAX_LENGTH + " characters");
        }
        if (password.isBlank()) {
            throw new WeakPasswordException("A password cannot be only spaces");
        }
    }
}
