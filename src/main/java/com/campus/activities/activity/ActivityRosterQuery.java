package com.campus.activities.activity;

import java.time.LocalDateTime;
import java.util.List;

import com.campus.activities.AttendanceRate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class ActivityRosterQuery {

    private final JdbcClient database;

    ActivityRosterQuery(JdbcClient database) {
        this.database = database;
    }

    Roster read(Activity activity) {
        var entries = database.sql("""
                SELECT r.participant_name, r.mobile, c.name AS college_name, s.checked_in_at
                FROM activity_registrations r
                JOIN colleges c ON c.id = r.college_id
                LEFT JOIN activity_attendances s ON s.registration_id = r.id
                WHERE r.activity_id = :activityId
                ORDER BY r.id
                """)
                .param("activityId", activity.id())
                .query((row, number) -> new Entry(
                        row.getString("participant_name"), row.getString("mobile"), row.getString("college_name"),
                        row.getObject("checked_in_at", LocalDateTime.class)))
                .list();
        if (activity.deleted()) {
            return new Roster(entries, null);
        }
        long attended = entries.stream().filter(row -> row.checkedInAt() != null).count();
        return new Roster(entries, new Summary(entries.size(), attended, entries.size() - attended,
                AttendanceRate.format(attended, entries.size())));
    }

    record Roster(List<Entry> entries, Summary summary) {}

    record Summary(long registered, long attended, long absent, String rate) {}

    record Entry(String name, String mobile, String collegeName, LocalDateTime checkedInAt) {}
}
