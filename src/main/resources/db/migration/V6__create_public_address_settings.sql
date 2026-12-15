CREATE TABLE public_address_settings (
    id TINYINT PRIMARY KEY,
    fixed_origin VARCHAR(512) NULL COMMENT 'NULL follows the current browser address',
    CONSTRAINT single_public_address CHECK (id = 1)
);
