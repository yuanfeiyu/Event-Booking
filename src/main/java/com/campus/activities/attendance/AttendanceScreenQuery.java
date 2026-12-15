package com.campus.activities.attendance;

import java.time.Clock;
import java.time.Duration;
import java.util.Optional;

import com.campus.activities.AttendanceSummary;
import com.campus.activities.CampusTime;
import com.campus.activities.activity.ActivityAccess;
import org.springframework.stereotype.Component;

@Component
class AttendanceScreenQuery {
    private final ActivityAccess activities;
    private final Clock clock;

    AttendanceScreenQuery(ActivityAccess activities, Clock clock) {
        this.activities = activities;
        this.clock = clock;
    }

    Optional<Snapshot> read(long id) {
        return activities.publishedAttendance(id).map(activity -> {
            var now = CampusTime.now(clock);
            var window = AttendanceWindow.at(activity.start(), activity.end(), now);
            var target = window == AttendanceWindow.NOT_STARTED
                    ? AttendanceWindow.opensAt(activity.start()) : activity.end();
            return new Snapshot(activity.title(), activity.publicId(), window,
                    Math.max(0, Duration.between(now, target).toMillis()), activity.summary());
        });
    }

    record Snapshot(String title, String publicId, AttendanceWindow window, long remainingMs,
            AttendanceSummary summary) {}
}
