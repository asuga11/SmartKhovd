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
