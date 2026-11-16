ALTER TABLE iam_memberships ADD COLUMN work_role VARCHAR(20) NOT NULL DEFAULT 'MEMBER';
-- Ephemeral H2 users are created by Hibernate after Flyway; fixtures set their work_role explicitly.
-- MySQL V28 performs the historical user-role backfill.
ALTER TABLE iam_memberships ADD CONSTRAINT chk_membership_work_role
CHECK (work_role IN ('DIRECTOR','WORKER','SUPPORTER','MODERATOR','MEMBER'));
