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

IF OBJECT_ID(N'dbo.login_sessions', N'U') IS NULL
BEGIN
    CREATE TABLE dbo.login_sessions (
        id varchar(36) NOT NULL PRIMARY KEY,
        expires_at datetimeoffset(7) NOT NULL,
        user_id int NOT NULL
    );
    CREATE INDEX ix_session_expiry ON dbo.login_sessions (expires_at);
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
        job_source varchar(20) NOT NULL CHECK (job_source IN ('JobHub', 'Remotive')),
        user_id int NOT NULL,
        CONSTRAINT uq_saved_job_owner_source_job UNIQUE (user_id, job_source, job_id)
    );
END;

COMMIT TRANSACTION;
