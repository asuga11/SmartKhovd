CREATE TABLE app_push_devices (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    installation_id CHAR(36) NOT NULL,
    project_id CHAR(36) NOT NULL,
    token VARCHAR(255) NOT NULL,
    token_hash CHAR(64) NULL UNIQUE,
    platform VARCHAR(7) NOT NULL,
    active BOOLEAN NOT NULL,
    registration_id CHAR(36) NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    CONSTRAINT uk_push_installation UNIQUE (installation_id, project_id),
    CONSTRAINT fk_push_device_user FOREIGN KEY (user_id) REFERENCES users(id)
);

CREATE INDEX idx_push_device_user ON app_push_devices(user_id,active);

CREATE TABLE app_push_deliveries (
    notification_id BIGINT NOT NULL,
    device_id BIGINT NOT NULL,
    registration_id CHAR(36) NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    attempts INT NOT NULL DEFAULT 0,
    ticket_id VARCHAR(100) NULL,
    next_attempt_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    lease_id CHAR(36) NULL,
    lease_until TIMESTAMP(6) NULL,
    created_at TIMESTAMP(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (notification_id,device_id),
    CONSTRAINT fk_push_delivery_device FOREIGN KEY (device_id) REFERENCES app_push_devices(id),
    CONSTRAINT fk_push_delivery_notification FOREIGN KEY (notification_id) REFERENCES app_notifications(id) ON DELETE CASCADE
);

CREATE INDEX idx_push_delivery_due ON app_push_deliveries(status,next_attempt_at,lease_until);
CREATE INDEX idx_push_delivery_created ON app_push_deliveries(created_at);
