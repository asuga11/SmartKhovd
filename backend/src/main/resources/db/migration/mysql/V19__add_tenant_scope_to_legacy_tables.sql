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
