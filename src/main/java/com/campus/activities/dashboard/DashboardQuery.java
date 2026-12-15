package com.campus.activities.dashboard;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.campus.activities.AttendanceSummary;
import com.campus.activities.CampusTime;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class DashboardQuery {
    private final JdbcClient database;
    private final Clock clock;

    DashboardQuery(JdbcClient database, Clock clock) {
        this.database = database;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    Overview read() {
        var now = CampusTime.now(clock);
        var rows = events(now, StatisticsRange.all());
        var ended = ended(rows, now);
        var upcoming = rows.stream().filter(row -> row.published() && row.start().isAfter(now)).limit(5).toList();
        return new Overview(rows.size(), rows.stream().mapToLong(Event::registered).sum(),
                rows.stream().mapToLong(Event::attended).sum(), summary(ended), upcoming, types(rows), trend(now.toLocalDate()));
    }

    static List<Event> ended(List<Event> events, LocalDateTime now) {
        return events.stream().filter(row -> row.published() && !row.end().isAfter(now)).toList();
    }

    static AttendanceSummary summary(List<Event> events) {
        return new AttendanceSummary(events.stream().mapToLong(Event::registered).sum(),
                events.stream().mapToLong(Event::attended).sum());
    }

    static Map<String, Long> types(List<Event> rows) {
        return rows.stream().filter(Event::published)
                .collect(Collectors.groupingBy(Event::type, LinkedHashMap::new, Collectors.counting()));
    }

    List<Event> events(LocalDateTime now, StatisticsRange range) {
        return database.sql("""
                SELECT a.id, a.title, t.name, a.starts_at, a.ends_at, a.registration_deadline,
                       a.capacity, a.published_at IS NOT NULL AS published,
                       COUNT(r.id) AS registered, COUNT(s.registration_id) AS attended
                FROM activities a JOIN activity_types t ON t.id = a.type_id
                LEFT JOIN activity_registrations r ON r.activity_id = a.id
                LEFT JOIN activity_attendances s ON s.registration_id = r.id
                WHERE a.deleted = FALSE AND DATE(a.starts_at) BETWEEN :start AND :end
                GROUP BY a.id, t.name
                ORDER BY a.starts_at, a.id
                """).param("start", range.start()).param("end", range.end())
                .query((rs, n) -> new Event(rs.getLong("id"), rs.getString("title"), rs.getString("name"),
                        rs.getObject("starts_at", LocalDateTime.class), rs.getObject("ends_at", LocalDateTime.class),
                        rs.getBoolean("published"), rs.getInt("capacity"), rs.getLong("registered"),
                        rs.getLong("attended"), now.isBefore(rs.getObject("registration_deadline", LocalDateTime.class))))
                .list();
    }

    private Map<String, Long> trend(LocalDate today) {
        var start = today.minusDays(6);
        Map<String, Long> days = new LinkedHashMap<>();
        start.datesUntil(today.plusDays(1)).forEach(day -> days.put(day.toString(), 0L));
        database.sql("""
                SELECT DATE(r.registered_at) AS day_of_registration, COUNT(*) AS total
                FROM activity_registrations r JOIN activities a ON r.activity_id = a.id
                WHERE a.deleted = FALSE AND r.registered_at >= :start AND r.registered_at < :end
                GROUP BY DATE(r.registered_at)
                """).param("start", start).param("end", today.plusDays(1))
                .query((rs, n) -> Map.entry(rs.getString("day_of_registration"), rs.getLong("total")))
                .list().forEach(entry -> days.put(entry.getKey(), entry.getValue()));
        return days;
    }

    record Event(long id, String title, String type, LocalDateTime start, LocalDateTime end,
            boolean published, int capacity, long registered, long attended, boolean open) {}

    record Overview(int total, long registrations, long attendances, AttendanceSummary ended,
            List<Event> upcoming, Map<String, Long> types, Map<String, Long> trend) {}
}
