package com.campus.activities.activity;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Optional;

import com.campus.activities.AttendanceSummary;
import com.campus.activities.MainlandMobile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class ActivityRosterQuery {
    private static final int PAGE_SIZE = 20;
    private static final String SOURCE = """
            FROM activity_registrations r
            JOIN activities a ON a.id = r.activity_id
            JOIN colleges c ON c.id = r.college_id
            LEFT JOIN activity_attendances s ON s.registration_id = r.id
            """;

    private static final String HISTORY = """
            (SELECT h.action_type FROM attendance_history h WHERE h.registration_id = r.id
             ORDER BY h.id DESC LIMIT 1) AS action_type,
            (SELECT COALESCE(MAX(h.id), 0) FROM attendance_history h WHERE h.registration_id = r.id) AS revision
            """;

    private final JdbcClient database;

    private final Clock clock;

    ActivityRosterQuery(JdbcClient database, Clock clock) {
        this.clock = clock;
        this.database = database;
    }

    List<College> colleges() {
        return database.sql("SELECT id, name FROM colleges ORDER BY id").query(College.class).list();
    }

    Optional<String> mobile(long id) {
        return database.sql("SELECT mobile FROM activity_registrations WHERE id = :id")
                .param("id", id).query(String.class).optional();
    }

    @Transactional(readOnly = true)
    Roster search(RosterFilter filter) {
        return read(filter, false);
    }

    @Transactional(readOnly = true)
    Roster details(Activity activity, int page) {
        return read(RosterFilter.forActivity(activity.id(), null, page), activity.deleted());
    }

    private Roster read(RosterFilter filter, boolean history) {
        var params = new HashMap<String, Object>();
        StringBuilder source = new StringBuilder(SOURCE).append("WHERE a.deleted = :deleted");
        params.put("deleted", history);
        if (filter.activityId() != null) {
            source.append(" AND a.id = :activity");
            params.put("activity", filter.activityId());
        }
        if (filter.collegeId() != null) {
            source.append(" AND c.id = :college");
            params.put("college", filter.collegeId());
        }
        if (filter.fromDate() != null) {
            source.append(" AND r.registered_at >= :start");
            params.put("start", filter.fromDate());
        }
        if (filter.toDate() != null) {
            source.append(" AND DATE(r.registered_at) <= :end");
            params.put("end", filter.toDate());
        }
        if (filter.title() != null && !filter.title().isBlank()) {
            source.append(" AND LOCATE(:title, a.title) > 0");
            params.put("title", filter.title().strip());
        }
        if (filter.name() != null && !filter.name().isBlank()) {
            source.append(" AND LOCATE(:name, r.participant_name) > 0");
            params.put("name", filter.name().strip());
        }
        if (filter.mobile() != null && !filter.mobile().isBlank()) {
            source.append(" AND LOCATE(:mobile, r.mobile) > 0");
            params.put("mobile", filter.mobile().strip());
        }
        var totals = database.sql("SELECT COUNT(*), COUNT(s.registration_id) " + source)
                .params(params).query((row, n) -> new AttendanceSummary(row.getLong(1), row.getLong(2))).single();
        long count = totals.registered();
        if (filter.attended() != null) {
            source.append(filter.attended() ? " AND s.registration_id IS NOT NULL" : " AND s.registration_id IS NULL");
            count = filter.attended() ? totals.attended() : totals.absent();
        }
        long pages = Math.max(1, Math.ceilDiv(count, PAGE_SIZE));
        long current = Math.clamp(filter.page() == null ? 1L : filter.page(), 1L, pages);
        var entries = database.sql("""
                SELECT r.id, a.id AS activity_id, a.title, r.participant_name, r.mobile, c.name AS college_name,
                       r.registered_at, s.checked_in_at,
                """ + HISTORY + source + " ORDER BY r.registered_at DESC, r.id DESC LIMIT :size OFFSET :offset")
                .params(params).param("size", PAGE_SIZE).param("offset", (current - 1) * PAGE_SIZE)
                .query((row, n) -> new Entry(row.getLong("id"), row.getLong("activity_id"), row.getString("title"),
                        row.getString("participant_name"), MainlandMobile.mask(row.getString("mobile")),
                        row.getString("college_name"), row.getObject("registered_at", LocalDateTime.class),
                        row.getObject("checked_in_at", LocalDateTime.class), row.getLong("revision"),
                        "MANUAL".equals(row.getString("action_type")))).list();
        return new Roster(entries, history ? null : totals, count, current, pages, clock.instant().toEpochMilli());
    }

    record College(long id, String name) {}

    record Roster(List<Entry> entries, AttendanceSummary summary, long count, long current, long pages, long serverMillis) {}

    record Entry(long id, long activityId, String title, String name, String maskedMobile, String collegeName,
            LocalDateTime registeredAt, LocalDateTime checkedInAt, long revision, boolean manual) {}
}
