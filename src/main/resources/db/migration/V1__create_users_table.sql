-- V1: users who can log in to the bank.
-- Flyway runs this exactly once per database and records it in flyway_schema_history.
-- Never edit this file after it has run; add a V2__... file instead.

CREATE TABLE users (
    id            BIGINT       GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name     VARCHAR(100) NOT NULL,
    email         VARCHAR(255) NOT NULL,
    password_hash VARCHAR(100) NOT NULL,   -- BCrypt hash (60 chars), never the raw password
    role          VARCHAR(20)  NOT NULL,
    status        VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT ck_users_role   CHECK (role IN ('CUSTOMER', 'ADMIN')),
    CONSTRAINT ck_users_status CHECK (status IN ('ACTIVE', 'DISABLED')),
    CONSTRAINT ck_users_email_lowercase CHECK (email = LOWER(email))
);

-- One account per email address. The app stores emails in lower case and the
-- CHECK above enforces it, so this index also blocks "Ann@x.com" vs "ann@x.com".
CREATE UNIQUE INDEX uk_users_email ON users (email);
