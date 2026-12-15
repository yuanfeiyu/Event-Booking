package com.campus.activities.activity;

import java.time.LocalDateTime;
import java.util.Optional;

import com.campus.activities.AttendanceSummary;

public interface ActivityAccess {

    Optional<Activity> findPublished(String publicId);

    Optional<Activity> findPublishedForReceipt(String publicId);

    Optional<String> findPublishedPublicId(long id);

    Optional<PublishedAttendance> publishedAttendance(long id);

    record PublishedAttendance(String title, String publicId, LocalDateTime start, LocalDateTime end,
            AttendanceSummary summary) {}

    // Call within the transaction that checks and writes the registration or attendance.
    Optional<LockedActivity> lockPublishedActivity(String publicId);

    long registrationCount(long activityId);

    record LockedActivity(long activityId, LocalDateTime startsAt, LocalDateTime endsAt, LocalDateTime registrationDeadline,
            int capacity) {}
}
