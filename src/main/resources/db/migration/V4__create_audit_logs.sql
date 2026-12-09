-- V4: audit log.
--
-- Answers "who did what, to what, when, from where, and did it work?" for every
-- security-relevant action: logins (including failed ones), account changes, money
-- movements (including rejected ones) and admin actions such as freezing an account.
--
-- Like the ledger it is append-only: an audit trail that can be edited proves nothing.

CREATE TABLE audit_logs (
    id            BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at   TIMESTAMPTZ  NOT NULL,
    actor_user_id BIGINT,                 -- null when nobody is authenticated (e.g. failed login)
    actor_role    VARCHAR(20),
    action        VARCHAR(50)  NOT NULL,  -- e.g. TRANSFER, ACCOUNT_FROZEN, LOGIN_FAILED
    outcome       VARCHAR(10)  NOT NULL,
    target_type   VARCHAR(30),            -- e.g. ACCOUNT, TRANSACTION, USER
    target_id     VARCHAR(64),            -- account number, transaction reference, user id
    client_ip     VARCHAR(45),            -- long enough for IPv6
    details       TEXT,                   -- small JSON object with extra context

    CONSTRAINT fk_audit_logs_actor FOREIGN KEY (actor_user_id) REFERENCES users (id),
    CONSTRAINT ck_audit_logs_outcome CHECK (outcome IN ('SUCCESS', 'FAILURE')),
    CONSTRAINT ck_audit_logs_actor_role CHECK (actor_role IS NULL OR actor_role IN ('CUSTOMER', 'ADMIN')),
    CONSTRAINT ck_audit_logs_details_size CHECK (details IS NULL OR length(details) <= 2000)
);

CREATE INDEX ix_audit_logs_occurred_at ON audit_logs (occurred_at DESC, id DESC);
CREATE INDEX ix_audit_logs_actor ON audit_logs (actor_user_id, occurred_at DESC);
CREATE INDEX ix_audit_logs_target ON audit_logs (target_type, target_id);

-- Reuse V3's function: any UPDATE or DELETE raises an error.
CREATE TRIGGER trg_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON audit_logs
    FOR EACH ROW EXECUTE FUNCTION ledger_forbid_change();

-- Admin transaction search filters by type and date.
CREATE INDEX ix_transactions_type_created ON transactions (type, created_at);
