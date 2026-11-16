ALTER TABLE iam_memberships ADD COLUMN work_role VARCHAR(20) NOT NULL DEFAULT 'MEMBER';
UPDATE iam_memberships m JOIN users u ON u.id=m.user_id
SET m.work_role=CASE WHEN u.role IN ('DIRECTOR','WORKER','SUPPORTER','MODERATOR','MEMBER') THEN u.role ELSE 'MEMBER' END;
ALTER TABLE iam_memberships ADD CONSTRAINT chk_membership_work_role
CHECK (work_role IN ('DIRECTOR','WORKER','SUPPORTER','MODERATOR','MEMBER'));
