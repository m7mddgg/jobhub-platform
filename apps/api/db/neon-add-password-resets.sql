-- Run in the Neon SQL editor as the database owner, before deploying an API with password reset. Safe to rerun.
CREATE TABLE IF NOT EXISTS password_resets (
    token_hash varchar(64) NOT NULL PRIMARY KEY,
    user_id int NOT NULL REFERENCES users(id),
    expires_at timestamptz(6) NOT NULL
);
