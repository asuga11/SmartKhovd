-- Legacy jobs are created by Hibernate after Flyway on a fresh H2 database.
ALTER TABLE IF EXISTS jobs ADD COLUMN IF NOT EXISTS is_public BOOLEAN DEFAULT FALSE NOT NULL;
