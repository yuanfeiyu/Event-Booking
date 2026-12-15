package com.campus.activities.dashboard;

import java.time.Clock;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import com.campus.activities.AttendanceRate;
import com.campus.activities.CampusTime;
import com.campus.activities.dashboard.DashboardQuery.Event;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
class StatisticsQuery {
    private final JdbcClient database;
    private final DashboardQuery dashboard;
    private final Clock clock;

    StatisticsQuery(JdbcClient database, DashboardQuery dashboard, Clock clock) {
        this.database = database;
        this.dashboard = dashboard;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    Report read(StatisticsRange range) {
        var now = CampusTime.now(clock);
        var events = dashboard.events(now, range);
        var published = events.stream().filter(Event::published).toList();
        var ended = published.stream().filter(event -> !event.end().isAfter(now)).toList();
        var trend = daily(range);
        var popular = published.stream().sorted(Comparator.comparingLong(Event::registered).reversed()
                .thenComparing(Event::start, Comparator.reverseOrder()).thenComparingLong(Event::id))
                .limit(10).map(Comparison::of).toList();
        var recent = ended.reversed().stream().limit(10).map(Comparison::of).toList();
        return new Report(events.size(), published.size(), published.stream().filter(Event::open).count(),
                trend.stream().mapToLong(Day::registrations).sum(), trend.stream().mapToLong(Day::attendances).sum(),
                ended.stream().mapToLong(Event::registered).sum(), ended.stream().mapToLong(Event::attended).sum(),
                trend, DashboardQuery.types(published), colleges(range), popular, recent);
    }

    private List<Day> daily(StatisticsRange range) {
        return database.sql("""
                SELECT event_day, SUM(registrations), SUM(attendances)
                FROM (
                    SELECT DATE(r.registered_at) event_day, COUNT(*) registrations, 0 attendances
                    FROM activity_registrations r JOIN activities a ON a.id = r.activity_id
                    WHERE a.deleted = FALSE AND DATE(r.registered_at) BETWEEN :start AND :end
                    GROUP BY DATE(r.registered_at)
                    UNION ALL
                    SELECT DATE(s.checked_in_at), 0, COUNT(*)
                    FROM activity_attendances s JOIN activity_registrations r ON r.id = s.registration_id
                    JOIN activities a ON a.id = r.activity_id
                    WHERE a.deleted = FALSE AND DATE(s.checked_in_at) BETWEEN :start AND :end
                    GROUP BY DATE(s.checked_in_at)
                ) daily GROUP BY event_day ORDER BY event_day
                """).param("start", range.start()).param("end", range.end())
                .query((row, n) -> new Day(row.getString(1), row.getLong(2), row.getLong(3))).list();
    }

    private List<College> colleges(StatisticsRange range) {
        return database.sql("""
                SELECT c.name, COUNT(*) total
                FROM activity_registrations r JOIN activities a ON a.id = r.activity_id
                JOIN colleges c ON c.id = r.college_id
                WHERE a.deleted = FALSE AND DATE(r.registered_at) BETWEEN :start AND :end
                GROUP BY c.name ORDER BY total DESC, c.name
                """).param("start", range.start()).param("end", range.end())
                .query((row, n) -> new College(row.getString(1), row.getLong(2))).list();
    }

    record Day(String date, long registrations, long attendances) {}
    record College(String name, long value) {}
    record Comparison(String title, String date, long registered, long attended, String rate) {
        static Comparison of(Event event) {
            return new Comparison(event.title(), event.start().toLocalDate().toString(), event.registered(),
                    event.attended(), AttendanceRate.format(event.attended(), event.registered()));
        }
    }

    record Report(int total, int published, long open, long registrations, long attendances,
            long endedRegistrations, long endedAttendances, List<Day> trend, Map<String, Long> types,
            List<College> colleges, List<Comparison> popular, List<Comparison> recent) {
        public String rate() {
            return AttendanceRate.format(endedAttendances, endedRegistrations);
        }
    }
}
