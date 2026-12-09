-- V3: money movement.
--
-- transactions   : one row per business event (a deposit, a withdrawal, a transfer).
-- ledger_entries : the double-entry bookkeeping lines for each transaction.
--
-- Double-entry rule: every transaction has at least two entries and the total of its
-- DEBIT entries equals the total of its CREDIT entries. Money is never created or
-- destroyed, only moved:
--   deposit    : DEBIT  bank cash         / CREDIT customer account
--   withdrawal : DEBIT  customer account  / CREDIT bank cash
--   transfer   : DEBIT  source account    / CREDIT destination account
-- For a customer account, CREDIT means money in and DEBIT means money out, exactly as on
-- a bank statement. "Bank cash" is the bank's own side of deposits and withdrawals.
--
-- Both tables are append-only: a posted transaction is never edited or deleted.
-- Mistakes are corrected with a new, reversing transaction, as in real banking.

CREATE TABLE transactions (
    id                     BIGINT        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reference              UUID          NOT NULL,
    type                   VARCHAR(20)   NOT NULL,
    amount                 NUMERIC(19,2) NOT NULL,
    currency               VARCHAR(3)    NOT NULL,
    source_account_id      BIGINT,                 -- money leaves this account
    destination_account_id BIGINT,                 -- money arrives in this account
    description            VARCHAR(140),
    initiated_by           BIGINT        NOT NULL,
    idempotency_key        VARCHAR(100),
    request_hash           VARCHAR(64),
    created_at             TIMESTAMPTZ   NOT NULL,

    CONSTRAINT uk_transactions_reference UNIQUE (reference),
    CONSTRAINT fk_transactions_source      FOREIGN KEY (source_account_id)      REFERENCES accounts (id),
    CONSTRAINT fk_transactions_destination FOREIGN KEY (destination_account_id) REFERENCES accounts (id),
    CONSTRAINT fk_transactions_initiated_by FOREIGN KEY (initiated_by)          REFERENCES users (id),
    CONSTRAINT ck_transactions_type   CHECK (type IN ('DEPOSIT', 'WITHDRAWAL', 'TRANSFER')),
    CONSTRAINT ck_transactions_amount CHECK (amount > 0),
    CONSTRAINT ck_transactions_currency CHECK (currency ~ '^[A-Z]{3}$'),
    -- Which accounts must be present depends on the type
    CONSTRAINT ck_transactions_shape CHECK (
        (type = 'DEPOSIT'    AND source_account_id IS NULL     AND destination_account_id IS NOT NULL) OR
        (type = 'WITHDRAWAL' AND source_account_id IS NOT NULL AND destination_account_id IS NULL) OR
        (type = 'TRANSFER'   AND source_account_id IS NOT NULL AND destination_account_id IS NOT NULL
                             AND source_account_id <> destination_account_id)),
    CONSTRAINT ck_transactions_idempotency CHECK ((idempotency_key IS NULL) = (request_hash IS NULL))
);

-- An idempotency key can be used once per user. This index is the final guarantee
-- that a retried request can never create a second transaction.
CREATE UNIQUE INDEX uk_transactions_idempotency
    ON transactions (initiated_by, idempotency_key) WHERE idempotency_key IS NOT NULL;

-- "How much has this account sent today?" (daily limit) and history queries.
CREATE INDEX ix_transactions_source_created      ON transactions (source_account_id, created_at);
CREATE INDEX ix_transactions_destination_created ON transactions (destination_account_id, created_at);
CREATE INDEX ix_transactions_created_at          ON transactions (created_at);


CREATE TABLE ledger_entries (
    id             BIGINT        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transaction_id BIGINT        NOT NULL,
    ledger_account VARCHAR(20)   NOT NULL,   -- CUSTOMER (a row in accounts) or BANK_CASH
    account_id     BIGINT,
    direction      VARCHAR(6)    NOT NULL,
    amount         NUMERIC(19,2) NOT NULL,
    balance_after  NUMERIC(19,2),            -- customer account balance right after this entry
    created_at     TIMESTAMPTZ   NOT NULL,

    CONSTRAINT fk_ledger_entries_transaction FOREIGN KEY (transaction_id) REFERENCES transactions (id),
    CONSTRAINT fk_ledger_entries_account     FOREIGN KEY (account_id)     REFERENCES accounts (id),
    CONSTRAINT ck_ledger_entries_ledger_account CHECK (ledger_account IN ('CUSTOMER', 'BANK_CASH')),
    CONSTRAINT ck_ledger_entries_direction CHECK (direction IN ('DEBIT', 'CREDIT')),
    CONSTRAINT ck_ledger_entries_amount    CHECK (amount > 0),
    CONSTRAINT ck_ledger_entries_balance_after CHECK (balance_after >= 0),
    -- Customer entries point at an account and record its balance; bank cash entries do neither
    CONSTRAINT ck_ledger_entries_account_link CHECK (
        (ledger_account = 'CUSTOMER'  AND account_id IS NOT NULL AND balance_after IS NOT NULL) OR
        (ledger_account = 'BANK_CASH' AND account_id IS NULL     AND balance_after IS NULL))
);

-- Statements and history read an account's entries newest-first.
CREATE INDEX ix_ledger_entries_account_created ON ledger_entries (account_id, created_at DESC, id DESC)
    WHERE account_id IS NOT NULL;
CREATE INDEX ix_ledger_entries_transaction ON ledger_entries (transaction_id);


-- Enforce "debits = credits" inside the database. A CONSTRAINT TRIGGER that is
-- DEFERRABLE INITIALLY DEFERRED runs at COMMIT, after all entries of the transaction
-- have been inserted, so the check sees the complete set. If the books don't balance,
-- the whole database transaction is rolled back.
CREATE FUNCTION ledger_check_balanced() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    total_debits  NUMERIC(19,2);
    total_credits NUMERIC(19,2);
    entry_count   INTEGER;
BEGIN
    SELECT COALESCE(SUM(amount) FILTER (WHERE direction = 'DEBIT'), 0),
           COALESCE(SUM(amount) FILTER (WHERE direction = 'CREDIT'), 0),
           COUNT(*)
      INTO total_debits, total_credits, entry_count
      FROM ledger_entries
     WHERE transaction_id = NEW.transaction_id;

    IF entry_count < 2 OR total_debits <> total_credits THEN
        RAISE EXCEPTION 'Unbalanced ledger for transaction %: % entries, debits %, credits %',
            NEW.transaction_id, entry_count, total_debits, total_credits
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NULL;
END;
$$;

CREATE CONSTRAINT TRIGGER trg_ledger_entries_balanced
    AFTER INSERT ON ledger_entries
    DEFERRABLE INITIALLY DEFERRED
    FOR EACH ROW EXECUTE FUNCTION ledger_check_balanced();


-- Append-only: refuse any UPDATE or DELETE on posted financial records.
CREATE FUNCTION ledger_forbid_change() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION '% is append-only: % is not allowed', TG_TABLE_NAME, TG_OP
        USING ERRCODE = 'insufficient_privilege';
END;
$$;

CREATE TRIGGER trg_transactions_append_only
    BEFORE UPDATE OR DELETE ON transactions
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();

CREATE TRIGGER trg_ledger_entries_append_only
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();
