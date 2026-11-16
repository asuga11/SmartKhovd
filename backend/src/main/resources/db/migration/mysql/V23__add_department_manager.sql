ALTER TABLE org_departments ADD COLUMN manager_user_id BIGINT NULL;
ALTER TABLE org_departments ADD CONSTRAINT fk_org_departments_manager FOREIGN KEY (manager_user_id) REFERENCES users(id);
CREATE INDEX idx_org_departments_manager ON org_departments(manager_user_id);
