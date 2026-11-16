-- H2 creates the legacy users table through Hibernate after Flyway runs.
ALTER TABLE meetings ADD COLUMN minutes_recorder_id BIGINT NULL;
ALTER TABLE meetings ADD COLUMN minutes_revision BIGINT NOT NULL DEFAULT 0;

CREATE TABLE meeting_minutes_entries (
    meeting_id BIGINT NOT NULL,
    entry_order INT NOT NULL,
    topic VARCHAR(150) NOT NULL,
    speaker_id BIGINT NULL,
    discussion VARCHAR(4000) NOT NULL,
    decision VARCHAR(2000) NOT NULL,
    PRIMARY KEY (meeting_id, entry_order),
    CONSTRAINT fk_minutes_entries_meeting FOREIGN KEY (meeting_id) REFERENCES meetings(id)
);
