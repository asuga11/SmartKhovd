CREATE TABLE work_plans (
    id BIGINT NOT NULL AUTO_INCREMENT,
    tenant_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    created_by BIGINT NOT NULL,
    created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id),
    KEY ix_work_plans_tenant_created (tenant_id, created_at),
    CONSTRAINT fk_work_plans_tenant FOREIGN KEY (tenant_id) REFERENCES ten_tenants(id),
    CONSTRAINT fk_work_plans_creator FOREIGN KEY (created_by) REFERENCES users(id)
);

ALTER TABLE jobs
    ADD COLUMN work_plan_id BIGINT NULL,
    ADD COLUMN plan_important BOOLEAN NOT NULL DEFAULT FALSE,
    ADD KEY ix_jobs_plan_tenant_due (work_plan_id, tenant_id, due_date),
    ADD CONSTRAINT fk_jobs_work_plan FOREIGN KEY (work_plan_id) REFERENCES work_plans(id) ON DELETE SET NULL;
