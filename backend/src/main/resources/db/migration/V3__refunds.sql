-- Refunds (ADR-0007): a REFUND transaction moves money back from the recipient of a transfer to
-- its sender and points at that transfer. Adding a nullable column changes no existing row, so
-- the append-only triggers are not involved.

ALTER TABLE ledger_transactions DROP CONSTRAINT ledger_transactions_kind_check;
ALTER TABLE ledger_transactions
    ADD CONSTRAINT ledger_transactions_kind_check CHECK (kind IN ('TOP_UP', 'TRANSFER', 'REFUND'));

ALTER TABLE ledger_transactions ADD COLUMN refund_of UUID REFERENCES ledger_transactions (id);
ALTER TABLE ledger_transactions
    ADD CONSTRAINT only_refunds_point_at_a_transaction CHECK ((kind = 'REFUND') = (refund_of IS NOT NULL));

CREATE INDEX ledger_transactions_refunds ON ledger_transactions (refund_of) WHERE refund_of IS NOT NULL;

-- Second line of defence, at commit time so that the refund's entries exist: a refund points at
-- a transfer, reverses its direction, and the refunds of a transfer never add up to more than it.
CREATE FUNCTION check_refund() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    original_kind TEXT;
    recipient     UUID;
    received      BIGINT;
    sender        UUID;
    payer         UUID;
    payee         UUID;
    refunded      NUMERIC;
BEGIN
    SELECT kind INTO original_kind FROM ledger_transactions WHERE id = NEW.refund_of;
    IF original_kind IS DISTINCT FROM 'TRANSFER' THEN
        RAISE EXCEPTION 'refund % points at %, which is a %, not a transfer',
            NEW.id, NEW.refund_of, original_kind
            USING ERRCODE = 'check_violation';
    END IF;

    SELECT account_id, amount INTO recipient, received
      FROM ledger_entries WHERE transaction_id = NEW.refund_of AND amount > 0;
    SELECT account_id INTO sender
      FROM ledger_entries WHERE transaction_id = NEW.refund_of AND amount < 0;
    SELECT account_id INTO payer
      FROM ledger_entries WHERE transaction_id = NEW.id AND amount < 0;
    SELECT account_id INTO payee
      FROM ledger_entries WHERE transaction_id = NEW.id AND amount > 0;
    IF payer IS DISTINCT FROM recipient OR payee IS DISTINCT FROM sender THEN
        RAISE EXCEPTION 'refund % must move money from % back to %, not from % to %',
            NEW.id, recipient, sender, payer, payee
            USING ERRCODE = 'check_violation';
    END IF;

    SELECT coalesce(sum(e.amount), 0) INTO refunded
      FROM ledger_transactions t
      JOIN ledger_entries e ON e.transaction_id = t.id AND e.amount > 0
     WHERE t.refund_of = NEW.refund_of;
    IF refunded > received THEN
        RAISE EXCEPTION 'refunds of % add up to %, more than the % it moved',
            NEW.refund_of, refunded, received
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER refund_within_its_transfer
    AFTER INSERT ON ledger_transactions
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW
    WHEN (NEW.refund_of IS NOT NULL)
    EXECUTE FUNCTION check_refund();
