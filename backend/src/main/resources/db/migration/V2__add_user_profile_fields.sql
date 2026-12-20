ALTER TABLE users
    ADD COLUMN about TEXT NULL,
    ADD COLUMN client_notes TEXT NULL,
    ADD COLUMN profile_photo MEDIUMBLOB NULL,
    ADD COLUMN profile_photo_content_type VARCHAR(32) NULL;
