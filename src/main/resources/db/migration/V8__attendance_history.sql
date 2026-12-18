CREATE TABLE attendance_history (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    registration_id BIGINT NOT NULL,
    action_type ENUM('LEGACY','SCAN','MANUAL','REVOKE') NOT NULL,
    checked_in_at DATETIME(6) NOT NULL,
    operated_at DATETIME(6) NOT NULL,
    operator_name VARCHAR(80),
    reason VARCHAR(200),
    INDEX attendance_history_version (registration_id, id),
    CONSTRAINT attendance_history_registration_fk FOREIGN KEY (registration_id) REFERENCES activity_registrations(id)
);

INSERT INTO attendance_history (registration_id, action_type, checked_in_at, operated_at)
SELECT registration_id, 'LEGACY', checked_in_at, checked_in_at FROM activity_attendances;
