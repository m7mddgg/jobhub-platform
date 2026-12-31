-- Run in the Neon SQL editor as the database owner, before deploying an API that confirms new accounts by email. Safe to rerun.
CREATE TABLE IF NOT EXISTS pending_accounts (
    token_hash varchar(64) NOT NULL PRIMARY KEY,
    email varchar(255) NOT NULL,
    password varchar(255) NOT NULL,
    details text NOT NULL,
    expires_at timestamptz(6) NOT NULL
);
CREATE INDEX IF NOT EXISTS ix_pending_email ON pending_accounts(email);
