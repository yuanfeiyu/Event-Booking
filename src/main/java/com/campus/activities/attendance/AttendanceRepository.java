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

    void log(long id, String action, LocalDateTime arrival, LocalDateTime now, String operator, String reason) {
        database.sql("""
                INSERT INTO attendance_history
                    (registration_id, action_type, checked_in_at, operated_at, operator_name, reason)
                VALUES (?, ?, ?, ?, ?, ?)
                """).param(id).param(action).param(arrival).param(now).param(operator).param(reason).update();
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
