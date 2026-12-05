CREATE TABLE activity_administrators (
    id BIGINT NOT NULL AUTO_INCREMENT,
    username VARCHAR(80) NOT NULL,
    password_digest VARCHAR(100) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE (username)
);

CREATE TABLE activity_types (
    id BIGINT NOT NULL,
    name VARCHAR(50) NOT NULL,
    PRIMARY KEY (id),
    UNIQUE (name)
);

INSERT INTO activity_types (id, name) VALUES
    (1, '讲座'),
    (2, '宣讲会'),
    (3, '就业指导会'),
    (4, '其他活动');

CREATE TABLE activities (
    id BIGINT NOT NULL AUTO_INCREMENT,
    public_id CHAR(36) CHARACTER SET ascii COLLATE ascii_bin NOT NULL,
    type_id BIGINT NOT NULL,
    title VARCHAR(120) NOT NULL,
    description TEXT NOT NULL,
    venue VARCHAR(120) NOT NULL,
    starts_at DATETIME(6) NOT NULL,
    ends_at DATETIME(6) NOT NULL,
    registration_deadline DATETIME(6) NOT NULL,
    capacity INT NOT NULL,
    published_at DATETIME(6) NULL,
    PRIMARY KEY (id),
    UNIQUE (public_id),
    CONSTRAINT activities_type_fk FOREIGN KEY (type_id) REFERENCES activity_types(id),
    CONSTRAINT activities_positive_capacity CHECK (capacity > 0),
    CONSTRAINT activities_time_order CHECK (registration_deadline <= starts_at AND starts_at < ends_at)
);
