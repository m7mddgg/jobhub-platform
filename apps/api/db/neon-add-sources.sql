-- Run in the Neon SQL editor as the database owner, before deploying an API that adds websites. Safe to rerun.
-- Allows bookmarks from the new websites. Existing rows are not changed.
BEGIN;
ALTER TABLE saved_jobs DROP CONSTRAINT IF EXISTS saved_jobs_job_source_check;
ALTER TABLE saved_jobs ADD CONSTRAINT saved_jobs_job_source_check
    CHECK (job_source IN ('JobHub', 'Remotive', 'Freelancer', 'Jobicy', 'WeWorkRemotely', 'AiTrainer'));
COMMIT;
