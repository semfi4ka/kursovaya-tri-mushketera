ALTER TABLE work_chats
    ADD COLUMN worker_last_read_message_id BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN employer_last_read_message_id BIGINT NOT NULL DEFAULT 0;
