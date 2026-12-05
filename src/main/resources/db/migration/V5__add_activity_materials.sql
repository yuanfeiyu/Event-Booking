ALTER TABLE activities
    ADD COLUMN live_url VARCHAR(2048) NULL,
    ADD COLUMN attachment_name VARCHAR(255) NULL,
    ADD COLUMN attachment_content MEDIUMBLOB NULL,
    ADD CONSTRAINT activities_attachment_complete CHECK ((attachment_name IS NULL) = (attachment_content IS NULL));
