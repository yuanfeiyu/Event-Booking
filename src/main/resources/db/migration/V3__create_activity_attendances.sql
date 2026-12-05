CREATE TABLE activity_attendances (
    registration_id BIGINT NOT NULL,
    checked_in_at DATETIME(6) NOT NULL,
    PRIMARY KEY (registration_id),
    CONSTRAINT attendances_registration_fk FOREIGN KEY (registration_id) REFERENCES activity_registrations(id)
);
