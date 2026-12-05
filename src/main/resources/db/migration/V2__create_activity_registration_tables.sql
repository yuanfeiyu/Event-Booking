CREATE TABLE colleges (
    id BIGINT NOT NULL,
    name VARCHAR(80) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE (name)
);

INSERT INTO colleges (id, name) VALUES
    (1, '计算机学院'),
    (2, '软件学院'),
    (3, '电子信息学院'),
    (4, '人文学院'),
    (5, '外国语学院');

CREATE TABLE activity_registrations (
    id BIGINT NOT NULL AUTO_INCREMENT,
    activity_id BIGINT NOT NULL,
    college_id BIGINT NOT NULL,
    participant_name VARCHAR(80) NOT NULL,
    mobile VARCHAR(11) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    registered_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT registrations_activity_fk FOREIGN KEY (activity_id) REFERENCES activities(id),
    CONSTRAINT registrations_college_fk FOREIGN KEY (college_id) REFERENCES colleges(id),
    CONSTRAINT registrations_activity_mobile_unique UNIQUE (activity_id, mobile)
);
