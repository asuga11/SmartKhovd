-- Combined MySQL migration script generated from V14-V19
-- MySQL 8.4 compatible

-- ===== migration/mysql/V14__create_legacy_application_core.sql =====
CREATE TABLE IF NOT EXISTS departments (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  code VARCHAR(50) NOT NULL,
  name VARCHAR(150) NOT NULL,
  description TEXT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_at DATETIME(6) NULL,
  updated_at DATETIME(6) NULL,
  UNIQUE KEY uk_departments_code (code),
  UNIQUE KEY uk_departments_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS users (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  username VARCHAR(100) NOT NULL,
  password_hash VARCHAR(255) NOT NULL,
  full_name VARCHAR(150) NULL,
  email VARCHAR(150) NULL,
  phone VARCHAR(30) NULL,
  role VARCHAR(255) NOT NULL,
  department_id BIGINT NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  last_login_at DATETIME(6) NULL,
  failed_attempts INT NOT NULL DEFAULT 0,
  locked_until DATETIME(6) NULL,
  created_by BIGINT NULL,
  created_at DATETIME(6) NULL,
  updated_at DATETIME(6) NULL,
  UNIQUE KEY uk_users_username (username),
  KEY idx_users_department_id (department_id),
  CONSTRAINT fk_users_department FOREIGN KEY (department_id) REFERENCES departments(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS tags (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  tag_code VARCHAR(50) NOT NULL,
  tag_number INT NOT NULL,
  name VARCHAR(100) NOT NULL,
  description TEXT NULL,
  department_id BIGINT NULL,
  color VARCHAR(20) NULL,
  is_active BOOLEAN NOT NULL DEFAULT TRUE,
  created_by BIGINT NULL,
  created_at DATETIME(6) NULL,
  updated_at DATETIME(6) NULL,
  UNIQUE KEY uk_tags_tag_code (tag_code),
  UNIQUE KEY uk_tags_tag_number (tag_number),
  UNIQUE KEY uk_tags_name (name),
  KEY idx_tags_department_id (department_id),
  CONSTRAINT fk_tags_department FOREIGN KEY (department_id) REFERENCES departments(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS requests (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  request_code VARCHAR(50) NOT NULL,
  title VARCHAR(200) NOT NULL,
  description TEXT NULL,
  requested_by BIGINT NOT NULL,
  department_id BIGINT NULL,
  accepted_by BIGINT NULL,
  status VARCHAR(255) NOT NULL,
  accepted_at DATETIME(6) NULL,
  created_at DATETIME(6) NULL,
  updated_at DATETIME(6) NULL,
  UNIQUE KEY uk_requests_request_code (request_code),
  KEY idx_requests_requested_by (requested_by),
  KEY idx_requests_department_id (department_id),
  CONSTRAINT fk_requests_department FOREIGN KEY (department_id) REFERENCES departments(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS jobs (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  job_code VARCHAR(50) NOT NULL,
  request_id BIGINT NULL,
  title VARCHAR(200) NOT NULL,
  description TEXT NULL,
  created_by BIGINT NOT NULL,
  assigned_to BIGINT NULL,
  department_id BIGINT NULL,
  accepted_at DATETIME(6) NULL,
  status VARCHAR(255) NOT NULL,
  is_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
  confirmed_by BIGINT NULL,
  confirmed_at DATETIME(6) NULL,
  due_date DATE NULL,
  created_at DATETIME(6) NULL,
  updated_at DATETIME(6) NULL,
  UNIQUE KEY uk_jobs_job_code (job_code),
  KEY idx_jobs_request_id (request_id),
  KEY idx_jobs_created_by_created_at (created_by, created_at),
  KEY idx_jobs_assigned_to_created_at (assigned_to, created_at),
  KEY idx_jobs_department_id (department_id),
  CONSTRAINT fk_jobs_department FOREIGN KEY (department_id) REFERENCES departments(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_tags (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  job_id BIGINT NOT NULL,
  tag_id BIGINT NOT NULL,
  assigned_by BIGINT NULL,
  is_primary BOOLEAN NOT NULL DEFAULT FALSE,
  created_at DATETIME(6) NULL,
  UNIQUE KEY uk_job_tags_job_id_tag_id (job_id, tag_id),
  KEY idx_job_tags_tag_id (tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_files (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  job_id BIGINT NULL,
  request_id BIGINT NULL,
  file_category VARCHAR(255) NOT NULL,
  original_file_name VARCHAR(255) NOT NULL,
  stored_file_name VARCHAR(255) NOT NULL,
  file_path TEXT NOT NULL,
  file_url TEXT NULL,
  file_extension VARCHAR(10) NOT NULL,
  mime_type VARCHAR(100) NOT NULL,
  file_size BIGINT NOT NULL,
  thumbnail_path TEXT NULL,
  image_width INT NULL,
  image_height INT NULL,
  filter_json JSON NULL,
  uploaded_by BIGINT NOT NULL,
  created_at DATETIME(6) NULL,
  KEY idx_job_files_job_id (job_id),
  KEY idx_job_files_request_id (request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS auth_tokens (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  user_id BIGINT NULL,
  username VARCHAR(100) NULL,
  token_type VARCHAR(255) NOT NULL,
  token_hash VARCHAR(64) NULL,
  jti VARCHAR(36) NULL,
  user_agent VARCHAR(512) NULL,
  ip_address VARCHAR(45) NULL,
  success BOOLEAN NOT NULL DEFAULT FALSE,
  fail_reason VARCHAR(100) NULL,
  issued_at DATETIME(6) NULL,
  expires_at DATETIME(6) NULL,
  revoked_at DATETIME(6) NULL,
  UNIQUE KEY uk_auth_tokens_jti (jti),
  KEY idx_auth_tokens_user_id (user_id),
  KEY idx_auth_tokens_expires_at (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activity_logs (
  id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
  log_type VARCHAR(255) NOT NULL,
  request_id BIGINT NULL,
  job_id BIGINT NULL,
  tag_id BIGINT NULL,
  target_user_id BIGINT NULL,
  user_id BIGINT NOT NULL,
  action VARCHAR(50) NULL,
  old_value VARCHAR(100) NULL,
  new_value VARCHAR(100) NULL,
  comment TEXT NULL,
  old_data JSON NULL,
  new_data JSON NULL,
  created_at DATETIME(6) NULL,
  KEY idx_activity_logs_job_id_created_at (job_id, created_at),
  KEY idx_activity_logs_type_target_user (log_type, target_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

--
-- ===== migration/mysql/V15__create_workspace_core.sql =====
CREATE TABLE IF NOT EXISTS ten_tenants (
    id BIGINT NOT NULL AUTO_INCREMENT,
    public_id CHAR(36) NOT NULL,
    name VARCHAR(150) NOT NULL,
    slug VARCHAR(80) NOT NULL,
    type VARCHAR(20) NOT NULL,
    parent_tenant_id BIGINT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_ten_tenants_public_id (public_id),
    UNIQUE KEY uk_ten_tenants_slug (slug),
    KEY idx_ten_tenants_parent (parent_tenant_id),
    CONSTRAINT fk_ten_tenants_parent FOREIGN KEY (parent_tenant_id) REFERENCES ten_tenants(id),
    CONSTRAINT chk_ten_tenants_type CHECK (type IN ('ORGANIZATION','CLUB'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS iam_memberships (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    tenant_id BIGINT NOT NULL,
    role VARCHAR(40) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    joined_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_iam_memberships_user_tenant (user_id, tenant_id),
    KEY idx_iam_memberships_tenant (tenant_id),
    CONSTRAINT fk_iam_memberships_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT fk_iam_memberships_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ten_organization_profiles (
    tenant_id BIGINT NOT NULL,
    registration_number VARCHAR(80) NULL,
    industry VARCHAR(120) NULL,
    address VARCHAR(255) NULL,
    phone VARCHAR(30) NULL,
    PRIMARY KEY (tenant_id),
    CONSTRAINT fk_ten_org_profile_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ten_club_profiles (
    tenant_id BIGINT NOT NULL,
    category VARCHAR(120) NULL,
    description TEXT NULL,
    president_user_id BIGINT NULL,
    PRIMARY KEY (tenant_id),
    KEY idx_ten_club_president (president_user_id),
    CONSTRAINT fk_ten_club_profile_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id),
    CONSTRAINT fk_ten_club_president FOREIGN KEY (president_user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

--
-- ===== migration/mysql/V16__require_workspace_logo.sql =====
ALTER TABLE ten_tenants ADD COLUMN logo_url VARCHAR(1000) NOT NULL DEFAULT '';

--
-- ===== migration/mysql/V17__add_membership_expiry.sql =====
ALTER TABLE iam_memberships ADD COLUMN expires_at DATE NULL;

--
-- ===== migration/mysql/V18__remove_tags.sql =====
DROP TABLE IF EXISTS job_tags;
DROP TABLE IF EXISTS tags;
ALTER TABLE activity_logs DROP COLUMN tag_id;

--
-- ===== migration/mysql/V19__add_tenant_scope_to_legacy_tables.sql =====
ALTER TABLE departments ADD COLUMN tenant_id BIGINT NULL;
ALTER TABLE requests ADD COLUMN tenant_id BIGINT NULL;
ALTER TABLE jobs ADD COLUMN tenant_id BIGINT NULL;
ALTER TABLE job_files ADD COLUMN tenant_id BIGINT NULL;
ALTER TABLE activity_logs ADD COLUMN tenant_id BIGINT NULL;

UPDATE departments d
SET d.tenant_id = COALESCE(
    (SELECT m.tenant_id FROM iam_memberships m
     JOIN users u ON u.id = m.user_id
     WHERE u.department_id = d.id AND m.status = 'ACTIVE'
     ORDER BY m.id LIMIT 1),
    (SELECT MIN(t.id) FROM ten_tenants t)
);

UPDATE requests r
SET r.tenant_id = COALESCE(
    (SELECT m.tenant_id FROM iam_memberships m
     WHERE m.user_id = r.requested_by AND m.status = 'ACTIVE'
     ORDER BY m.id LIMIT 1),
    (SELECT MIN(t.id) FROM ten_tenants t)
);

UPDATE jobs j
SET j.tenant_id = COALESCE(
    (SELECT m.tenant_id FROM iam_memberships m
     WHERE m.user_id = COALESCE(j.assigned_to, j.created_by) AND m.status = 'ACTIVE'
     ORDER BY m.id LIMIT 1),
    (SELECT m.tenant_id FROM iam_memberships m
     WHERE m.user_id = j.created_by AND m.status = 'ACTIVE'
     ORDER BY m.id LIMIT 1),
    (SELECT MIN(t.id) FROM ten_tenants t)
);

UPDATE job_files f
SET f.tenant_id = COALESCE(
    (SELECT j.tenant_id FROM jobs j WHERE j.id = f.job_id),
    (SELECT r.tenant_id FROM requests r WHERE r.id = f.request_id),
    (SELECT m.tenant_id FROM iam_memberships m
     WHERE m.user_id = f.uploaded_by AND m.status = 'ACTIVE'
     ORDER BY m.id LIMIT 1),
    (SELECT MIN(t.id) FROM ten_tenants t)
);

UPDATE activity_logs a
SET a.tenant_id = COALESCE(
    (SELECT j.tenant_id FROM jobs j WHERE j.id = a.job_id),
    (SELECT r.tenant_id FROM requests r WHERE r.id = a.request_id),
    (SELECT m.tenant_id FROM iam_memberships m
     WHERE m.user_id = a.user_id AND m.status = 'ACTIVE'
     ORDER BY m.id LIMIT 1),
    (SELECT MIN(t.id) FROM ten_tenants t)
);

ALTER TABLE departments MODIFY tenant_id BIGINT NOT NULL;
ALTER TABLE requests MODIFY tenant_id BIGINT NOT NULL;
ALTER TABLE jobs MODIFY tenant_id BIGINT NOT NULL;
ALTER TABLE job_files MODIFY tenant_id BIGINT NOT NULL;
ALTER TABLE activity_logs MODIFY tenant_id BIGINT NOT NULL;

ALTER TABLE departments ADD CONSTRAINT fk_departments_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id);
ALTER TABLE requests ADD CONSTRAINT fk_requests_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id);
ALTER TABLE jobs ADD CONSTRAINT fk_jobs_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id);
ALTER TABLE job_files ADD CONSTRAINT fk_job_files_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id);
ALTER TABLE activity_logs ADD CONSTRAINT fk_activity_logs_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id);

CREATE INDEX idx_departments_tenant ON departments(tenant_id);
CREATE INDEX idx_requests_tenant ON requests(tenant_id);
CREATE INDEX idx_jobs_tenant ON jobs(tenant_id);
CREATE INDEX idx_job_files_tenant ON job_files(tenant_id);
CREATE INDEX idx_activity_logs_tenant ON activity_logs(tenant_id);

ALTER TABLE departments DROP INDEX uk_departments_code;
ALTER TABLE departments DROP INDEX uk_departments_name;
ALTER TABLE departments ADD CONSTRAINT uk_departments_tenant_code UNIQUE (tenant_id, code);
ALTER TABLE departments ADD CONSTRAINT uk_departments_tenant_name UNIQUE (tenant_id, name);
ALTER TABLE requests DROP INDEX uk_requests_request_code;
ALTER TABLE requests ADD CONSTRAINT uk_requests_tenant_code UNIQUE (tenant_id, request_code);
ALTER TABLE jobs DROP INDEX uk_jobs_job_code;
ALTER TABLE jobs ADD CONSTRAINT uk_jobs_tenant_code UNIQUE (tenant_id, job_code);

--
