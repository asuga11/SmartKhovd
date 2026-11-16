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
