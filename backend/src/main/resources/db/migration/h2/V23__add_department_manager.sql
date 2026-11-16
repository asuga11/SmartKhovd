ALTER TABLE org_departments ADD COLUMN manager_user_id BIGINT NULL;
CREATE INDEX idx_org_departments_manager ON org_departments(manager_user_id);
-- The test profile creates users through Hibernate after Flyway runs.
