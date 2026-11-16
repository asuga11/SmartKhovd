INSERT INTO mod_modules(code,name,is_core) VALUES ('MEETINGS','Хурал',FALSE);

INSERT INTO mod_tenant_modules(tenant_id,module_id,status)
SELECT tm.tenant_id, meeting.id, 'ENABLED'
FROM mod_tenant_modules tm
JOIN mod_modules existing ON existing.id=tm.module_id
CROSS JOIN mod_modules meeting
WHERE meeting.code='MEETINGS' AND tm.status='ENABLED'
  AND existing.code IN ('JOBS','REQUESTS','DEPARTMENTS','MEMBERS','REPORTS')
GROUP BY tm.tenant_id, meeting.id
HAVING COUNT(*)=5;

CREATE TABLE meetings (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    title VARCHAR(150) NOT NULL,
    location VARCHAR(200) NOT NULL,
    agenda VARCHAR(4000) NOT NULL,
    starts_at DATETIME(3) NOT NULL,
    attendance_token CHAR(36) NULL,
    attendance_until DATETIME(3) NULL,
    CONSTRAINT fk_meetings_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id),
    INDEX idx_meetings_tenant_starts (tenant_id, starts_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE meeting_attendance (
    meeting_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    checked_in_at DATETIME(3) NOT NULL,
    PRIMARY KEY (meeting_id, user_id),
    CONSTRAINT fk_meeting_attendance_meeting FOREIGN KEY (meeting_id) REFERENCES meetings(id),
    CONSTRAINT fk_meeting_attendance_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
