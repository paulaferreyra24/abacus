-- People who sign in (ADR-0006). Each user owns exactly one wallet.

CREATE TABLE users (
    id            UUID PRIMARY KEY,
    email         TEXT NOT NULL UNIQUE CHECK (email = lower(email) AND char_length(email) <= 254),
    name          TEXT NOT NULL CHECK (char_length(name) BETWEEN 2 AND 60),
    password_hash TEXT NOT NULL,
    wallet_id     UUID NOT NULL UNIQUE REFERENCES accounts (id),
    created_at    TIMESTAMPTZ NOT NULL
);

-- Every sign-in attempt, for the throttle. Unknown emails are recorded too, on purpose.
CREATE TABLE sign_in_attempts (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    email        TEXT NOT NULL,
    succeeded    BOOLEAN NOT NULL,
    attempted_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX sign_in_attempts_by_email ON sign_in_attempts (email, id DESC);
