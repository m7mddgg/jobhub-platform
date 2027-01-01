-- Run manually against an EMPTY, dedicated SQL Server database with dbo as default schema.
-- This script contains only schema definitions. It never imports users or creates an admin.
SET NOCOUNT ON;
SET XACT_ABORT ON;
IF DB_ID() <= 4 OR EXISTS (SELECT 1 FROM sys.tables WHERE is_ms_shipped = 0)
    THROW 51010, 'Select an empty application database.', 1;

BEGIN TRANSACTION;

CREATE TABLE dbo.users (
    id int IDENTITY PRIMARY KEY,
    first_name nvarchar(100) NOT NULL,
    last_name nvarchar(100) NOT NULL,
    email nvarchar(255) NOT NULL,
    password nvarchar(255) NOT NULL,
    email_confirmed bit NOT NULL DEFAULT 0,
    created_at datetimeoffset(7),
    phone nvarchar(20),
    specialization nvarchar(150),
    skills nvarchar(500),
    experience nvarchar(1000),
    role varchar(20) NOT NULL CHECK (role IN ('USER', 'ADMIN')),
    CONSTRAINT uq_users_email UNIQUE (email)
);

CREATE TABLE dbo.jobs (
    id int IDENTITY PRIMARY KEY,
    title nvarchar(150) NOT NULL,
    company nvarchar(150) NOT NULL,
    description nvarchar(2000) NOT NULL,
    required_skills nvarchar(500),
    salary decimal(12,2) CHECK (salary >= 0),
    location nvarchar(150),
    job_type varchar(20) NOT NULL CHECK (job_type IN ('FULL_TIME', 'PART_TIME', 'FREELANCE')),
    created_at datetime2(7),
    closed_at datetime2(7)
);

CREATE TABLE dbo.applications (
    id int IDENTITY PRIMARY KEY,
    user_id int NOT NULL REFERENCES dbo.users(id),
    job_id int NOT NULL REFERENCES dbo.jobs(id),
    status varchar(20) NOT NULL CHECK (status IN ('PENDING', 'ACCEPTED', 'REJECTED')),
    applied_at datetime2(7),
    CONSTRAINT uq_applications_user_job UNIQUE (user_id, job_id)
);
CREATE INDEX ix_applications_job ON dbo.applications(job_id);

CREATE TABLE dbo.login_sessions (
    id varchar(36) NOT NULL PRIMARY KEY,
    expires_at datetimeoffset(7) NOT NULL,
    user_id int NOT NULL REFERENCES dbo.users(id)
);
CREATE INDEX ix_session_expiry ON dbo.login_sessions(expires_at);

CREATE TABLE dbo.password_resets (
    token_hash varchar(64) NOT NULL PRIMARY KEY,
    user_id int NOT NULL REFERENCES dbo.users(id),
    expires_at datetimeoffset(7) NOT NULL
);

CREATE TABLE dbo.pending_accounts (
    token_hash varchar(64) NOT NULL PRIMARY KEY,
    email nvarchar(255) NOT NULL,
    password varchar(255) NOT NULL,
    details nvarchar(max) NOT NULL,
    expires_at datetimeoffset(7) NOT NULL
);
CREATE INDEX ix_pending_email ON dbo.pending_accounts(email);

CREATE TABLE dbo.social_logins (
    id varchar(300) NOT NULL PRIMARY KEY,
    user_id int NOT NULL REFERENCES dbo.users(id)
);

CREATE TABLE dbo.sent_emails (
    id bigint IDENTITY PRIMARY KEY,
    kind varchar(20) NOT NULL CHECK (kind IN ('SIGN_UP', 'RESET')),
    sent_at datetimeoffset(7) NOT NULL
);

CREATE TABLE dbo.assistant_days (
    day_date date NOT NULL PRIMARY KEY,
    messages int NOT NULL
);

CREATE TABLE dbo.user_resumes (
    user_id int NOT NULL PRIMARY KEY REFERENCES dbo.users(id),
    pdf varbinary(max) NOT NULL
);

CREATE TABLE dbo.saved_jobs (
    id bigint IDENTITY PRIMARY KEY,
    job_id bigint NOT NULL,
    saved_at datetimeoffset(7) NOT NULL,
    job_snapshot nvarchar(max) NOT NULL,
    job_source varchar(20) NOT NULL CHECK (job_source IN ('JobHub', 'Remotive', 'Freelancer', 'Jobicy', 'WeWorkRemotely', 'AiTrainer')),
    user_id int NOT NULL REFERENCES dbo.users(id),
    CONSTRAINT uq_saved_job_owner_source_job UNIQUE (user_id, job_source, job_id)
);

CREATE TABLE dbo.seen_jobs (
    job_key varchar(60) PRIMARY KEY,
    fingerprint bigint NOT NULL,
    first_seen datetimeoffset(7) NOT NULL,
    posted_before datetimeoffset(7)
);

CREATE TABLE dbo.source_copies (
    source varchar(20) PRIMARY KEY,
    fetched_at datetimeoffset(7) NOT NULL,
    jobs varbinary(max) NOT NULL
);

CREATE TABLE dbo.admin_actions (
    id bigint IDENTITY PRIMARY KEY,
    admin_id int NOT NULL,
    action varchar(20) NOT NULL,
    target varchar(60) NOT NULL,
    happened_at datetimeoffset(7) NOT NULL
);

CREATE TABLE dbo.job_reports (
    job_key varchar(60) PRIMARY KEY,
    title nvarchar(300) NOT NULL,
    url varchar(1000) NOT NULL,
    closed int NOT NULL,
    wrong_link int NOT NULL,
    wrong_details int NOT NULL,
    scam int NOT NULL,
    last_at datetimeoffset(7) NOT NULL,
    hidden bit NOT NULL
);

CREATE TABLE dbo.saved_searches (
    id bigint IDENTITY PRIMARY KEY,
    user_id int NOT NULL REFERENCES dbo.users(id),
    words nvarchar(100) NOT NULL,
    source varchar(100) NOT NULL,
    egypt_only bit NOT NULL,
    min_pay int NOT NULL,
    kind varchar(20) NOT NULL,
    seen_at datetimeoffset(7) NOT NULL
);

CREATE INDEX ix_saved_searches_user ON dbo.saved_searches(user_id);

COMMIT TRANSACTION;
