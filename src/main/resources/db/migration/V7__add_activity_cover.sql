ALTER TABLE activities
    ADD COLUMN cover_type VARCHAR(16) NULL,
    ADD COLUMN cover_content MEDIUMBLOB NULL,
    ADD CONSTRAINT activity_cover_complete CHECK ((cover_type IS NULL) = (cover_content IS NULL));
