CREATE TABLE meeting_minutes_replies (
    meeting_id BIGINT NOT NULL,
    entry_order INT NOT NULL,
    reply_order INT NOT NULL,
    responder_id BIGINT NOT NULL,
    reply_text VARCHAR(4000) NOT NULL,
    PRIMARY KEY (meeting_id, entry_order, reply_order),
    CONSTRAINT fk_minutes_reply_entry FOREIGN KEY (meeting_id, entry_order)
        REFERENCES meeting_minutes_entries(meeting_id, entry_order) ON DELETE CASCADE,
    CONSTRAINT fk_minutes_reply_user FOREIGN KEY (responder_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
