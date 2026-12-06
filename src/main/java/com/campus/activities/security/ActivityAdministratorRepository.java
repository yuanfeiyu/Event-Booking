package com.campus.activities.security;

import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ActivityAdministratorRepository {

    private final JdbcClient database;

    ActivityAdministratorRepository(JdbcClient database) {
        this.database = database;
    }

    Optional<Administrator> find(String username) {
        return database.sql("""
                SELECT username, password_digest FROM activity_administrators WHERE username = :username
                """)
                .param("username", username)
                .query((row, number) -> new Administrator(row.getString("username"), row.getString("password_digest")))
                .optional();
    }

    boolean hasAdministrator() {
        return database.sql("SELECT EXISTS (SELECT 1 FROM activity_administrators)").query(Boolean.class).single();
    }

    void create(String username, String passwordDigest) {
        database.sql("""
                INSERT INTO activity_administrators (username, password_digest) VALUES (:username, :password)
                """)
                .param("username", username)
                .param("password", passwordDigest)
                .update();
    }

    record Administrator(String username, String passwordDigest) {}
}
