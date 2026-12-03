package dev.abacus.application;

/** Port: one-way password hashing (Argon2id in production, ADR-0006). */
public interface PasswordHasher {

    String hash(String password);

    boolean matches(String password, String hash);
}
