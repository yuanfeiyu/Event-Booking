package com.campus.activities;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class RegistrationRepository {

    private final JdbcClient database;

    RegistrationRepository(JdbcClient database) {
        this.database = database;
    }

    List<College> colleges() {
        return database.sql("SELECT id, name FROM colleges ORDER BY id")
                .query((row, number) -> new College(row.getLong("id"), row.getString("name")))
                .list();
    }

    boolean hasCollege(long collegeId) {
        return database.sql("SELECT EXISTS (SELECT 1 FROM colleges WHERE id = :id)")
                .param("id", collegeId).query(Boolean.class).single();
    }

    Optional<RegistrationWindow> lockPublishedActivity(String publicId) {
        return database.sql("""
                SELECT id, registration_deadline, capacity
                FROM activities
                WHERE public_id = :publicId AND published_at IS NOT NULL
                FOR UPDATE
                """)
                .param("publicId", publicId)
                .query((row, number) -> new RegistrationWindow(
                        row.getLong("id"), row.getObject("registration_deadline", LocalDateTime.class),
                        row.getInt("capacity")))
                .optional();
    }

    boolean exists(long activityId, String mobile) {
        return database.sql("""
                SELECT EXISTS (
                    SELECT 1 FROM activity_registrations WHERE activity_id = :activityId AND mobile = :mobile
                )
                """)
                .param("activityId", activityId)
                .param("mobile", mobile)
                .query(Boolean.class)
                .single();
    }

    long count(long activityId) {
        return database.sql("SELECT COUNT(*) FROM activity_registrations WHERE activity_id = :activityId")
                .param("activityId", activityId)
                .query(Long.class)
                .single();
    }

    void save(long activityId, RegistrationForm form, LocalDateTime now) {
        database.sql("""
                INSERT INTO activity_registrations (activity_id, college_id, participant_name, mobile, registered_at)
                VALUES (:activityId, :collegeId, :name, :mobile, :registeredAt)
                """)
                .param("activityId", activityId)
                .param("collegeId", form.collegeId())
                .param("name", form.name())
                .param("mobile", form.mobile())
                .param("registeredAt", now)
                .update();
    }

    List<RegistrationEntry> list(long activityId) {
        return database.sql("""
                SELECT r.participant_name, r.mobile, c.name AS college_name
                FROM activity_registrations r
                JOIN colleges c ON c.id = r.college_id
                WHERE r.activity_id = :activityId
                ORDER BY r.id
                """)
                .param("activityId", activityId)
                .query((row, number) -> new RegistrationEntry(
                        row.getString("participant_name"), row.getString("mobile"), row.getString("college_name")))
                .list();
    }

    record RegistrationWindow(long activityId, LocalDateTime deadline, int capacity) {}

    record College(long id, String name) {}

    record RegistrationEntry(String name, String mobile, String collegeName) {}
}
