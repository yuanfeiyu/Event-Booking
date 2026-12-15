package com.campus.activities.attendance;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Optional;

import com.campus.activities.AttendanceRate;
import com.campus.activities.CampusTime;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class AttendanceScreenQuery {
    private final JdbcClient database;
    private final Clock clock;

    AttendanceScreenQuery(JdbcClient database, Clock clock) {
        this.database = database;
        this.clock = clock;
    }

    Optional<Snapshot> read(long id) {
        return database.sql("""
                SELECT a.title, a.public_id, a.starts_at, a.ends_at,
                       COUNT(r.id) AS registered, COUNT(s.registration_id) AS attended
                FROM activities a
                LEFT JOIN activity_registrations r ON a.id = r.activity_id
                LEFT JOIN activity_attendances s ON r.id = s.registration_id
                WHERE a.id = :id AND a.deleted = FALSE AND a.published_at IS NOT NULL
                GROUP BY a.id
                """).param("id", id).query((row, n) -> {
                    var start = row.getObject("starts_at", LocalDateTime.class);
                    var end = row.getObject("ends_at", LocalDateTime.class);
                    var now = CampusTime.now(clock);
                    var window = AttendanceWindow.at(start, end, now);
                    var target = window == AttendanceWindow.NOT_STARTED ? AttendanceWindow.opensAt(start) : end;
                    return new Snapshot(row.getString("title"), row.getString("public_id"), window,
                            Math.max(0, Duration.between(now, target).toMillis()),
                            row.getLong("registered"), row.getLong("attended"));
                }).optional();
    }

    record Snapshot(String title, String publicId, AttendanceWindow window, long remainingMs,
            long registered, long attended) {
        long absent() { return registered - attended; }
        String rate() { return AttendanceRate.format(attended, registered); }
    }
}
