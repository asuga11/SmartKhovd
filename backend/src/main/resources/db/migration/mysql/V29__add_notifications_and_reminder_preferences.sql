CREATE TABLE app_notifications (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    tenant_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    event_key VARCHAR(180) NOT NULL,
    kind VARCHAR(40) NOT NULL,
    resource_type VARCHAR(20) NOT NULL,
    resource_id BIGINT NOT NULL,
    title VARCHAR(250) NOT NULL,
    message VARCHAR(400) NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    read_at DATETIME(6) NULL,
    CONSTRAINT fk_notification_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id),
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT uk_notification_event UNIQUE (tenant_id,user_id,event_key),
    INDEX idx_notification_inbox (tenant_id,user_id,read_at,id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE app_notification_preferences (
    tenant_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    reminders_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    PRIMARY KEY (tenant_id,user_id),
    CONSTRAINT fk_notification_pref_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id),
    CONSTRAINT fk_notification_pref_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
