package com.campus.activities.attendance;

import java.time.LocalDateTime;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class AttendanceRepository {

    private final JdbcClient database;

    AttendanceRepository(JdbcClient database) {
        this.database = database;
    }

    boolean exists(long registrationId) {
        return database.sql("SELECT EXISTS (SELECT 1 FROM activity_attendances WHERE registration_id = :registrationId)")
                .param("registrationId", registrationId)
                .query(Boolean.class)
                .single();
    }

    void checkIn(long registrationId, LocalDateTime now) {
        database.sql("""
                INSERT INTO activity_attendances (registration_id, checked_in_at)
                VALUES (:registrationId, :checkedInAt)
                """)
                .param("registrationId", registrationId)
                .param("checkedInAt", now)
                .update();
    }
}
