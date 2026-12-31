-- Run in the Neon SQL editor as the database owner, before deploying an API that checks who confirmed an email. Safe to rerun.
ALTER TABLE users ADD COLUMN IF NOT EXISTS email_confirmed boolean NOT NULL DEFAULT false;
