-- Run once per installation, or rerun safely, against the existing SQL Server database.
-- Existing listings stay open. No application or account records are reassigned.
SET NOCOUNT ON;
SET XACT_ABORT ON;

IF DB_NAME() <> N'jobhub_db'
    THROW 51000, 'Select the jobhub_db database before running this upgrade.', 1;

IF OBJECT_ID(N'dbo.users', N'U') IS NULL
   OR OBJECT_ID(N'dbo.jobs', N'U') IS NULL
   OR OBJECT_ID(N'dbo.applications', N'U') IS NULL
    THROW 51001, 'The original JobHub tables must already exist in dbo.', 1;

BEGIN TRANSACTION;

IF COL_LENGTH(N'dbo.jobs', N'closed_at') IS NULL
    ALTER TABLE dbo.jobs ADD closed_at datetime2(7) NULL;

IF COL_LENGTH(N'dbo.users', N'email_confirmed') IS NULL
    ALTER TABLE dbo.users ADD email_confirmed bit NOT NULL DEFAULT 0;

IF COL_LENGTH(N'dbo.users', N'created_at') IS NULL
    ALTER TABLE dbo.users ADD created_at datetimeoffset(7) NULL;

IF OBJECT_ID(N'dbo.sent_emails', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.sent_emails (
        id bigint IDENTITY(1, 1) NOT NULL PRIMARY KEY,
        kind varchar(20) NOT NULL CHECK (kind IN ('SIGN_UP', 'RESET')),
        sent_at datetimeoffset(7) NOT NULL
    );
END;

IF OBJECT_ID(N'dbo.assistant_days', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.assistant_days (
        day_date date NOT NULL PRIMARY KEY,
        messages int NOT NULL
    );
END;

IF OBJECT_ID(N'dbo.source_copies', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.source_copies (
        source varchar(20) PRIMARY KEY,
        fetched_at datetimeoffset(7) NOT NULL,
        jobs varbinary(max) NOT NULL
    );

    CREATE TABLE dbo.admin_actions (
        id bigint IDENTITY(1, 1) NOT NULL PRIMARY KEY,
        admin_id int NOT NULL,
        action varchar(20) NOT NULL,
        target varchar(60) NOT NULL,
        happened_at datetimeoffset(7) NOT NULL
    );
END;

IF OBJECT_ID(N'dbo.seen_jobs', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.seen_jobs (
        job_key varchar(60) PRIMARY KEY,
        fingerprint bigint NOT NULL,
        first_seen datetimeoffset(7) NOT NULL,
        posted_before datetimeoffset(7)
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
END;

IF OBJECT_ID(N'dbo.login_sessions', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.login_sessions (
        id varchar(36) NOT NULL PRIMARY KEY,
        expires_at datetimeoffset(7) NOT NULL,
        user_id int NOT NULL
    );
    CREATE INDEX ix_session_expiry ON dbo.login_sessions (expires_at);
END;

IF OBJECT_ID(N'dbo.password_resets', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.password_resets (
        token_hash varchar(64) NOT NULL PRIMARY KEY,
        user_id int NOT NULL,
        expires_at datetimeoffset(7) NOT NULL
    );
END;

IF OBJECT_ID(N'dbo.pending_accounts', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.pending_accounts (
        token_hash varchar(64) NOT NULL PRIMARY KEY,
        email nvarchar(255) NOT NULL,
        password varchar(255) NOT NULL,
        details nvarchar(max) NOT NULL,
        expires_at datetimeoffset(7) NOT NULL
    );
    CREATE INDEX ix_pending_email ON dbo.pending_accounts(email);
END;

IF OBJECT_ID(N'dbo.social_logins', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.social_logins (
        id varchar(300) NOT NULL PRIMARY KEY,
        user_id int NOT NULL
    );
END;

IF OBJECT_ID(N'dbo.user_resumes', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.user_resumes (
        user_id int NOT NULL PRIMARY KEY,
        pdf varbinary(max) NOT NULL
    );
END;

IF OBJECT_ID(N'dbo.saved_jobs', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.saved_jobs (
        id bigint IDENTITY(1, 1) NOT NULL PRIMARY KEY,
        job_id bigint NOT NULL,
        saved_at datetimeoffset(7) NOT NULL,
        job_snapshot nvarchar(max) NOT NULL,
        job_source varchar(20) NOT NULL CHECK (job_source IN ('JobHub', 'Remotive', 'Freelancer', 'Jobicy', 'WeWorkRemotely', 'AiTrainer')),
        user_id int NOT NULL,
        CONSTRAINT uq_saved_job_owner_source_job UNIQUE (user_id, job_source, job_id)
    );
END;

-- Older installations do not accept bookmarks from the newest websites.
DECLARE @old_check sysname = (
    SELECT TOP 1 name FROM sys.check_constraints
    WHERE parent_object_id = OBJECT_ID(N'dbo.saved_jobs')
      AND definition LIKE N'%job_source%' AND definition NOT LIKE N'%AiTrainer%');
IF @old_check IS NOT NULL
BEGIN
    DECLARE @drop_check nvarchar(400) = N'ALTER TABLE dbo.saved_jobs DROP CONSTRAINT ' + QUOTENAME(@old_check);
    EXEC sys.sp_executesql @drop_check;
    ALTER TABLE dbo.saved_jobs ADD CONSTRAINT ck_saved_jobs_source
        CHECK (job_source IN ('JobHub', 'Remotive', 'Freelancer', 'Jobicy', 'WeWorkRemotely', 'AiTrainer'));
END;

COMMIT TRANSACTION;
