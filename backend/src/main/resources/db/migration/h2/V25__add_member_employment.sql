ALTER TABLE iam_memberships ADD COLUMN department_id BIGINT;
ALTER TABLE iam_memberships ADD COLUMN position VARCHAR(150);
ALTER TABLE iam_memberships ADD CONSTRAINT fk_membership_department FOREIGN KEY (department_id) REFERENCES org_departments(id) ON DELETE SET NULL;
