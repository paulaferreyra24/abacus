-- The ledger (ADR-0003). The domain enforces every rule first; these constraints are the
-- second line of defence, so that a bug fails a transaction instead of corrupting the books.

CREATE TABLE accounts (
    id         UUID PRIMARY KEY,
    type       TEXT NOT NULL CHECK (type IN ('USER', 'SYSTEM')),
    currency   TEXT NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    balance    BIGINT NOT NULL,
    alias      TEXT UNIQUE CHECK (alias ~ '^[a-z0-9]+(\.[a-z0-9]+)*$' AND char_length(alias) BETWEEN 6 AND 30),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT user_balance_never_negative CHECK (type = 'SYSTEM' OR balance >= 0),
    CONSTRAINT only_users_have_aliases CHECK ((type = 'USER') = (alias IS NOT NULL))
);

CREATE TABLE ledger_transactions (
    id          UUID PRIMARY KEY,
    kind        TEXT NOT NULL CHECK (kind IN ('TOP_UP', 'TRANSFER')),
    currency    TEXT NOT NULL CHECK (currency ~ '^[A-Z]{3}$'),
    description TEXT NOT NULL CHECK (char_length(description) <= 140),
    posted_at   TIMESTAMPTZ NOT NULL
);

CREATE TABLE ledger_entries (
    -- Increasing id: the history cursor (keyset pagination) and the order entries happened in.
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transaction_id UUID NOT NULL REFERENCES ledger_transactions (id),
    account_id     UUID NOT NULL REFERENCES accounts (id),
    amount         BIGINT NOT NULL CHECK (amount <> 0),
    balance_after  BIGINT NOT NULL,
    UNIQUE (transaction_id, account_id)
);

CREATE INDEX ledger_entries_history ON ledger_entries (account_id, id DESC);

CREATE TABLE idempotency_keys (
    account_id     UUID NOT NULL REFERENCES accounts (id),
    key            TEXT NOT NULL CHECK (char_length(key) BETWEEN 1 AND 100),
    request_hash   TEXT NOT NULL,
    transaction_id UUID NOT NULL REFERENCES ledger_transactions (id),
    created_at     TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (account_id, key)
);

-- History is append-only (R6): no UPDATE, DELETE or TRUNCATE on the ledger, ever.
CREATE FUNCTION reject_ledger_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'the ledger is append-only: % on % is not allowed', TG_OP, TG_TABLE_NAME
        USING ERRCODE = 'restrict_violation';
END;
$$;

CREATE TRIGGER ledger_transactions_append_only
    BEFORE UPDATE OR DELETE ON ledger_transactions
    FOR EACH ROW EXECUTE FUNCTION reject_ledger_change();
CREATE TRIGGER ledger_transactions_no_truncate
    BEFORE TRUNCATE ON ledger_transactions
    FOR EACH STATEMENT EXECUTE FUNCTION reject_ledger_change();
CREATE TRIGGER ledger_entries_append_only
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION reject_ledger_change();
CREATE TRIGGER ledger_entries_no_truncate
    BEFORE TRUNCATE ON ledger_entries
    FOR EACH STATEMENT EXECUTE FUNCTION reject_ledger_change();

-- Every transaction balances, at commit time: deferred, so entries can be inserted one by one.
CREATE FUNCTION check_transaction_balances() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    entry_count INT;
    entry_sum   NUMERIC;
    wrong_currency INT;
BEGIN
    SELECT count(*), coalesce(sum(e.amount), 0),
           count(*) FILTER (WHERE a.currency <> t.currency)
      INTO entry_count, entry_sum, wrong_currency
      FROM ledger_entries e
      JOIN accounts a ON a.id = e.account_id
      JOIN ledger_transactions t ON t.id = e.transaction_id
     WHERE e.transaction_id = NEW.transaction_id;

    IF entry_count < 2 OR entry_sum <> 0 OR wrong_currency > 0 THEN
        RAISE EXCEPTION 'unbalanced ledger transaction %: % entries, sum %, % in another currency',
            NEW.transaction_id, entry_count, entry_sum, wrong_currency
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER ledger_transaction_balances
    AFTER INSERT ON ledger_entries
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION check_transaction_balances();

-- Where money enters the system on a top-up. Fixed id so that every environment agrees.
INSERT INTO accounts (id, type, currency, balance, alias, created_at)
VALUES ('00000000-0000-0000-0000-000000000001', 'SYSTEM', 'ARS', 0, NULL, now());
