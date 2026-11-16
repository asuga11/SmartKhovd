ALTER TABLE job_files
    ADD COLUMN request_id BIGINT NULL,
    ADD INDEX idx_job_files_request_id (request_id);
