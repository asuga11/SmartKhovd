ALTER TABLE meetings
    ADD COLUMN minutes_recorder_id BIGINT NULL,
    ADD COLUMN minutes_revision BIGINT NOT NULL DEFAULT 0,
    ADD CONSTRAINT fk_meetings_minutes_recorder FOREIGN KEY (minutes_recorder_id) REFERENCES users(id);

CREATE TABLE meeting_minutes_entries (
    meeting_id BIGINT NOT NULL,
    entry_order INT NOT NULL,
    topic VARCHAR(150) NOT NULL,
    speaker_id BIGINT NULL,
    discussion VARCHAR(4000) NOT NULL,
    decision VARCHAR(2000) NOT NULL,
    PRIMARY KEY (meeting_id, entry_order),
    CONSTRAINT fk_minutes_entries_meeting FOREIGN KEY (meeting_id) REFERENCES meetings(id),
    CONSTRAINT fk_minutes_entries_speaker FOREIGN KEY (speaker_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
