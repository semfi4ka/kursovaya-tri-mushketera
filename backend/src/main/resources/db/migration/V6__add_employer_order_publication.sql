ALTER TABLE users ADD COLUMN role ENUM('USER', 'EMPLOYER') NOT NULL DEFAULT 'USER';

ALTER TABLE orders
    ADD COLUMN employer_id BIGINT NULL,
    ADD COLUMN submission_id VARCHAR(36) NULL,
    ADD COLUMN image_content_type VARCHAR(100) NULL,
    ADD CONSTRAINT fk_orders_employer FOREIGN KEY (employer_id) REFERENCES users (id),
    ADD CONSTRAINT uq_orders_employer_submission UNIQUE (employer_id, submission_id);

UPDATE orders SET image_content_type = CASE
    WHEN LEFT(image, 3) = X'FFD8FF' THEN 'image/jpeg'
    ELSE 'image/png'
END WHERE image IS NOT NULL;
