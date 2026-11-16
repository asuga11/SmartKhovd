-- Hibernate create-drop creates the legacy tables after Flyway in this test profile.
-- Keep V19 safely no-op when those tables do not exist yet.
ALTER TABLE IF EXISTS departments ADD COLUMN IF NOT EXISTS tenant_id BIGINT;
ALTER TABLE IF EXISTS requests ADD COLUMN IF NOT EXISTS tenant_id BIGINT;
ALTER TABLE IF EXISTS jobs ADD COLUMN IF NOT EXISTS tenant_id BIGINT;
ALTER TABLE IF EXISTS job_files ADD COLUMN IF NOT EXISTS tenant_id BIGINT;
ALTER TABLE IF EXISTS activity_logs ADD COLUMN IF NOT EXISTS tenant_id BIGINT;
