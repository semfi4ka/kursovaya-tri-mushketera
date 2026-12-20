CREATE TABLE work_chats (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    order_id BIGINT NOT NULL,
    worker_id BIGINT NOT NULL,
    employer_id BIGINT NOT NULL,
    updated_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_work_chats_order FOREIGN KEY (order_id) REFERENCES orders (id),
    CONSTRAINT fk_work_chats_worker FOREIGN KEY (worker_id) REFERENCES users (id),
    CONSTRAINT fk_work_chats_employer FOREIGN KEY (employer_id) REFERENCES users (id),
    CONSTRAINT uq_work_chats_order_worker UNIQUE (order_id, worker_id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;

CREATE TABLE chat_messages (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    chat_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    message_text VARCHAR(2000) NOT NULL,
    created_at TIMESTAMP(6) NOT NULL,
    CONSTRAINT fk_chat_messages_chat FOREIGN KEY (chat_id) REFERENCES work_chats (id),
    CONSTRAINT fk_chat_messages_sender FOREIGN KEY (sender_id) REFERENCES users (id)
) CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
