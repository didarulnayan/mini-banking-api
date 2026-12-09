-- V2: bank accounts. Each account belongs to exactly one user (customer).
-- Money columns are NUMERIC(19,2): exact decimal arithmetic, never floating point.
-- The constraints below are the last line of defence: even buggy Java code
-- cannot store a negative balance, an unknown status or a duplicate account number.

CREATE TABLE accounts (
    id                   BIGINT        GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_number       VARCHAR(13)   NOT NULL,
    user_id              BIGINT        NOT NULL,
    account_type         VARCHAR(20)   NOT NULL,
    currency             VARCHAR(3)    NOT NULL,
    balance              NUMERIC(19,2) NOT NULL DEFAULT 0,
    daily_transfer_limit NUMERIC(19,2) NOT NULL,
    status               VARCHAR(20)   NOT NULL DEFAULT 'ACTIVE',
    version              BIGINT        NOT NULL DEFAULT 0,   -- optimistic-lock counter (JPA @Version)
    created_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ   NOT NULL DEFAULT now(),
    closed_at            TIMESTAMPTZ,

    CONSTRAINT fk_accounts_user
        FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,   -- never delete a user who has accounts
    CONSTRAINT uk_accounts_account_number UNIQUE (account_number),
    CONSTRAINT ck_accounts_number_format  CHECK (account_number ~ '^[1-9][0-9]{12}$'),
    CONSTRAINT ck_accounts_type           CHECK (account_type IN ('SAVINGS', 'CURRENT')),
    CONSTRAINT ck_accounts_status         CHECK (status IN ('ACTIVE', 'FROZEN', 'CLOSED')),
    CONSTRAINT ck_accounts_currency       CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_accounts_balance_non_negative CHECK (balance >= 0),
    CONSTRAINT ck_accounts_daily_limit_positive CHECK (daily_transfer_limit > 0),
    -- closed_at is set exactly when the account is CLOSED
    CONSTRAINT ck_accounts_closed_at CHECK ((status = 'CLOSED') = (closed_at IS NOT NULL))
);

-- "Show me my accounts" looks accounts up by owner; without this index PostgreSQL
-- would scan the whole table. (The UNIQUE constraint already indexes account_number.)
CREATE INDEX ix_accounts_user_id ON accounts (user_id);
