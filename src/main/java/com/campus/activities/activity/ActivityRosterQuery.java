package com.campus.activities.activity;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ActivityRosterQuery {

    private final JdbcClient database;

    ActivityRosterQuery(JdbcClient database) {
        this.database = database;
    }

    List<Entry> list(long activityId) {
        return database.sql("""
                SELECT r.participant_name, r.mobile, c.name AS college_name, s.checked_in_at
                FROM activity_registrations r
                JOIN colleges c ON c.id = r.college_id
                LEFT JOIN activity_attendances s ON s.registration_id = r.id
                WHERE r.activity_id = :activityId
                ORDER BY r.id
                """)
                .param("activityId", activityId)
                .query((row, number) -> new Entry(
                        row.getString("participant_name"), row.getString("mobile"), row.getString("college_name"),
                        row.getObject("checked_in_at", LocalDateTime.class)))
                .list();
    }

    record Entry(String name, String mobile, String collegeName, LocalDateTime checkedInAt) {}
}
