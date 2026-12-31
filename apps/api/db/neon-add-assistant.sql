-- Run in the Neon SQL editor as the database owner, before deploying an API with the assistant. Safe to rerun.
CREATE TABLE IF NOT EXISTS assistant_days (
    day_date date PRIMARY KEY,
    messages int NOT NULL
);
