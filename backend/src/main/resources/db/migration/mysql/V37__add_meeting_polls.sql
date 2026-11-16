CREATE TABLE meeting_polls (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    meeting_id BIGINT NOT NULL,
    question VARCHAR(300) NOT NULL,
    closed BOOLEAN NOT NULL DEFAULT FALSE,
    CONSTRAINT fk_poll_meeting FOREIGN KEY (meeting_id) REFERENCES meetings(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_poll_meeting ON meeting_polls(meeting_id,id);

CREATE TABLE meeting_poll_options (
    poll_id BIGINT NOT NULL,
    option_number INT NOT NULL,
    label VARCHAR(150) NOT NULL,
    PRIMARY KEY (poll_id,option_number),
    CONSTRAINT fk_poll_option_poll FOREIGN KEY (poll_id) REFERENCES meeting_polls(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE meeting_poll_votes (
    poll_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    option_number INT NOT NULL,
    PRIMARY KEY (poll_id,user_id),
    CONSTRAINT fk_poll_vote_option FOREIGN KEY (poll_id,option_number)
        REFERENCES meeting_poll_options(poll_id,option_number),
    CONSTRAINT fk_poll_vote_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE INDEX idx_poll_vote_option ON meeting_poll_votes(poll_id,option_number);
