CREATE DATABASE IF NOT EXISTS ajliin_management
    CHARACTER SET utf8mb4
    COLLATE utf8mb4_unicode_ci;

USE ajliin_management;

CREATE TABLE IF NOT EXISTS departments (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(150) NOT NULL,
    description TEXT NULL,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at DATETIME(6) NULL,
    updated_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_departments_tenant_code (tenant_id, code),
    UNIQUE KEY uk_departments_tenant_name (tenant_id, name),
    KEY idx_departments_tenant (tenant_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS users (
    id BIGINT NOT NULL AUTO_INCREMENT,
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
    PRIMARY KEY (id),
    UNIQUE KEY uk_users_username (username),
    KEY idx_users_department_id (department_id),
    CONSTRAINT fk_users_department
        FOREIGN KEY (department_id) REFERENCES departments (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- Phase 1 platform core. Each organization or club is its own tenant.
CREATE TABLE IF NOT EXISTS ten_tenants (
    id BIGINT NOT NULL AUTO_INCREMENT,
    public_id CHAR(36) NOT NULL,
    name VARCHAR(150) NOT NULL,
    logo_url VARCHAR(1000) NOT NULL DEFAULT '',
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
    expires_at DATE NULL,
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

CREATE TABLE IF NOT EXISTS requests (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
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
    PRIMARY KEY (id),
    UNIQUE KEY uk_requests_request_code (request_code),
    KEY idx_requests_requested_by (requested_by),
    KEY idx_requests_department_id (department_id),
    CONSTRAINT fk_requests_department
        FOREIGN KEY (department_id) REFERENCES departments (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS jobs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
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
    PRIMARY KEY (id),
    UNIQUE KEY uk_jobs_job_code (job_code),
    KEY idx_jobs_request_id (request_id),
    KEY idx_jobs_created_by_created_at (created_by, created_at),
    KEY idx_jobs_assigned_to_created_at (assigned_to, created_at),
    KEY idx_jobs_department_id (department_id),
    CONSTRAINT fk_jobs_department
        FOREIGN KEY (department_id) REFERENCES departments (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS job_files (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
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
    PRIMARY KEY (id),
    KEY idx_job_files_job_id (job_id),
    KEY idx_job_files_request_id (request_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS auth_tokens (
    id BIGINT NOT NULL AUTO_INCREMENT,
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
    PRIMARY KEY (id),
    UNIQUE KEY uk_auth_tokens_jti (jti),
    KEY idx_auth_tokens_user_id (user_id),
    KEY idx_auth_tokens_expires_at (expires_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activity_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    log_type VARCHAR(255) NOT NULL,
    request_id BIGINT NULL,
    job_id BIGINT NULL,
    target_user_id BIGINT NULL,
    user_id BIGINT NOT NULL,
    action VARCHAR(50) NULL,
    old_value VARCHAR(100) NULL,
    new_value VARCHAR(100) NULL,
    comment TEXT NULL,
    old_data JSON NULL,
    new_data JSON NULL,
    created_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    KEY idx_activity_logs_job_id_created_at (job_id, created_at),
    KEY idx_activity_logs_type_target_user (log_type, target_user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
