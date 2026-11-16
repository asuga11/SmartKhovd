CREATE TABLE IF NOT EXISTS iam_roles (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NULL,
    name VARCHAR(80) NOT NULL,
    code VARCHAR(40) NOT NULL,
    is_system TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_iam_roles_tenant_code (tenant_id, code),
    KEY idx_iam_roles_tenant (tenant_id),
    CONSTRAINT fk_iam_roles_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS iam_permissions (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(80) NOT NULL,
    module_code VARCHAR(40) NOT NULL,
    description VARCHAR(255) NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_iam_permissions_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS iam_role_permissions (
    role_id BIGINT NOT NULL,
    permission_id BIGINT NOT NULL,
    PRIMARY KEY (role_id, permission_id),
    CONSTRAINT fk_iam_role_permissions_role FOREIGN KEY (role_id) REFERENCES iam_roles(id),
    CONSTRAINT fk_iam_role_permissions_perm FOREIGN KEY (permission_id) REFERENCES iam_permissions(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS iam_invitations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    email VARCHAR(150) NOT NULL,
    token_hash CHAR(64) NOT NULL,
    role_code VARCHAR(40) NOT NULL,
    invited_by BIGINT NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    UNIQUE KEY uk_iam_invitations_token (token_hash),
    KEY idx_iam_invitations_tenant (tenant_id),
    CONSTRAINT fk_iam_invitations_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id),
    CONSTRAINT fk_iam_invitations_user FOREIGN KEY (invited_by) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS mod_modules (
    id BIGINT NOT NULL AUTO_INCREMENT,
    code VARCHAR(40) NOT NULL,
    name VARCHAR(80) NOT NULL,
    is_core TINYINT(1) NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    UNIQUE KEY uk_mod_modules_code (code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS mod_tenant_modules (
    tenant_id BIGINT NOT NULL,
    module_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ENABLED',
    PRIMARY KEY (tenant_id, module_id),
    CONSTRAINT fk_mod_tenant_modules_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id),
    CONSTRAINT fk_mod_tenant_modules_module FOREIGN KEY (module_id) REFERENCES mod_modules(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sys_audit_logs (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NULL,
    actor_user_id BIGINT NULL,
    action VARCHAR(80) NOT NULL,
    resource_type VARCHAR(80) NOT NULL,
    resource_id VARCHAR(80) NULL,
    details VARCHAR(500) NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY idx_sys_audit_tenant (tenant_id, created_at),
    CONSTRAINT fk_sys_audit_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS ten_settings (
    tenant_id BIGINT NOT NULL,
    setting_key VARCHAR(80) NOT NULL,
    setting_value VARCHAR(500) NULL,
    PRIMARY KEY (tenant_id, setting_key),
    CONSTRAINT fk_ten_settings_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

INSERT IGNORE INTO iam_roles (tenant_id, name, code, is_system) VALUES
(NULL, 'Platform Super Admin', 'SUPER_ADMIN', 1),
(NULL, 'Platform Support', 'PLATFORM_SUPPORT', 1),
(NULL, 'Organization Owner', 'ORG_OWNER', 1),
(NULL, 'Organization Admin', 'ORG_ADMIN', 1),
(NULL, 'Club Owner', 'CLUB_OWNER', 1),
(NULL, 'Club Admin', 'CLUB_ADMIN', 1),
(NULL, 'HR Manager', 'HR_MANAGER', 1),
(NULL, 'Finance Manager', 'FINANCE_MANAGER', 1),
(NULL, 'Member', 'MEMBER', 1);

INSERT IGNORE INTO iam_permissions (code, module_code, description) VALUES
('dashboard.read', 'CORE', 'Tenant dashboard'),
('membership.read', 'CORE', 'List tenant members'),
('membership.invite', 'CORE', 'Invite tenant members'),
('role.read', 'CORE', 'List roles'),
('role.assign', 'CORE', 'Assign role permissions'),
('module.read', 'CORE', 'View enabled modules'),
('module.manage', 'CORE', 'Enable or disable modules'),
('audit.read', 'CORE', 'Read audit logs'),
('organization.create', 'CORE', 'Create organization workspace'),
('club.create', 'CORE', 'Create club workspace'),
('settings.read', 'CORE', 'Read tenant settings'),
('settings.write', 'CORE', 'Update tenant settings');

INSERT IGNORE INTO iam_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM iam_roles r JOIN iam_permissions p
WHERE r.tenant_id IS NULL AND r.code IN ('SUPER_ADMIN','ORG_OWNER','ORG_ADMIN','CLUB_OWNER','CLUB_ADMIN');

INSERT IGNORE INTO iam_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM iam_roles r JOIN iam_permissions p
WHERE r.tenant_id IS NULL AND r.code IN ('MEMBER','HR_MANAGER','FINANCE_MANAGER','PLATFORM_SUPPORT')
  AND p.code IN ('dashboard.read','membership.read','module.read');

INSERT IGNORE INTO mod_modules (code, name, is_core) VALUES
('CORE', 'Core Platform', 1),
('HR', 'Human Resources', 0),
('FINANCE', 'Finance', 0),
('PROJECTS', 'Projects', 0),
('EVENTS', 'Events', 0),
('DOCUMENTS', 'Documents', 0),
('INVENTORY', 'Inventory', 0);

INSERT IGNORE INTO mod_tenant_modules (tenant_id, module_id, status)
SELECT t.id, m.id, 'ENABLED'
FROM ten_tenants t
JOIN mod_modules m ON m.is_core = 1;

INSERT IGNORE INTO ten_settings (tenant_id, setting_key, setting_value)
SELECT id, 'locale', 'mn-MN' FROM ten_tenants;
