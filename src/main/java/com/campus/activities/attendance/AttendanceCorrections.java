package com.campus.activities.attendance;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import com.campus.activities.CampusTime;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.springframework.http.HttpStatus.*;

@Service
class AttendanceCorrections {
    private final JdbcClient db;
    private final AttendanceRepository records;
    private final Clock clock;

    AttendanceCorrections(JdbcClient db, AttendanceRepository records, Clock clock) {
        this.db = db;
        this.records = records;
        this.clock = clock;
    }

    record Event(String actionType, LocalDateTime checkedInAt, LocalDateTime operatedAt,
                 String operatorName, String reason) {}

    List<Event> history(long activity, long id) {
        return db.sql("""
                SELECT h.action_type, h.checked_in_at, h.operated_at, h.operator_name, h.reason
                FROM attendance_history h JOIN activity_registrations r ON h.registration_id = r.id
                WHERE r.activity_id = ? AND r.id = ? ORDER BY h.id DESC
                """).param(activity).param(id).query(Event.class).list();
    }

    record Schedule(LocalDateTime startsAt, LocalDateTime endsAt) {}
    record State(LocalDateTime registeredAt, LocalDateTime checkedInAt, long revision) {}

    @Transactional(isolation = Isolation.READ_COMMITTED)
    void correct(long activity, long id, long revision, String action, LocalDateTime arrival,
                 String reason, String operator) {
        reason = reason.strip();
        if (reason.isBlank() || reason.length() > 200) throw new ResponseStatusException(BAD_REQUEST);
        // Share the activity lock with self check-in, edits and deletion.
        var schedule = db.sql("""
                SELECT starts_at, ends_at FROM activities
                WHERE id = ? AND published_at IS NOT NULL AND deleted = FALSE FOR UPDATE
                """).param(activity).query(Schedule.class).optional()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        var state = db.sql("""
                SELECT r.registered_at, s.checked_in_at,
                    (SELECT COALESCE(MAX(id), 0) FROM attendance_history WHERE registration_id = r.id) AS revision
                FROM activity_registrations r LEFT JOIN activity_attendances s ON s.registration_id = r.id
                WHERE r.activity_id = ? AND r.id = ?
                """).param(activity).param(id).query(State.class).optional()
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND));
        // Each change advances the revision, including a revoke followed by another check-in.
        if (state.revision() != revision) throw new ResponseStatusException(CONFLICT);
        var now = CampusTime.now(clock);
        switch (action) {
            case "MANUAL" -> {
                if (state.checkedInAt() != null) throw new ResponseStatusException(CONFLICT);
                if (arrival == null || arrival.isBefore(state.registeredAt()) || arrival.isAfter(now)
                        || AttendanceWindow.at(schedule.startsAt(), schedule.endsAt(), arrival) != AttendanceWindow.OPEN)
                    throw new ResponseStatusException(UNPROCESSABLE_ENTITY);
                records.checkIn(id, arrival);
            }
            case "REVOKE" -> {
                arrival = state.checkedInAt();
                if (arrival == null) throw new ResponseStatusException(CONFLICT);
                db.sql("DELETE FROM activity_attendances WHERE registration_id = ?").param(id).update();
            }
            default -> throw new ResponseStatusException(BAD_REQUEST);
        }
        records.log(id, action, arrival, now, operator, reason);
    }
}
