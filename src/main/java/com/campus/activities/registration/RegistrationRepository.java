package com.campus.activities.registration;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class RegistrationRepository implements RegistrationLookup {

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

    @Override
    public Optional<Long> findId(long activityId, String mobile) {
        return database.sql("SELECT id FROM activity_registrations WHERE activity_id = :activityId AND mobile = :mobile")
                .param("activityId", activityId)
                .param("mobile", mobile)
                .query(Long.class)
                .optional();
    }

    void save(long activityId, RegistrationSubmission submission, LocalDateTime now) {
        database.sql("""
                INSERT INTO activity_registrations (activity_id, college_id, participant_name, mobile, registered_at)
                VALUES (:activityId, :collegeId, :name, :mobile, :registeredAt)
                """)
                .param("activityId", activityId)
                .param("collegeId", submission.collegeId())
                .param("name", submission.name())
                .param("mobile", submission.mobile())
                .param("registeredAt", now)
                .update();
    }

    record College(long id, String name) {}
}
