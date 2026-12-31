-- Run in the Neon SQL editor as the database owner, before deploying an API with Google and LinkedIn sign-in. Safe to rerun.
CREATE TABLE IF NOT EXISTS social_logins (
    id varchar(300) NOT NULL PRIMARY KEY,
    user_id int NOT NULL REFERENCES users(id)
);
