package com.campus.activities.attendance;

import java.time.Clock;
import java.time.LocalDateTime;

import com.campus.activities.CampusTime;
import com.campus.activities.activity.ActivityAccess;
import com.campus.activities.registration.RegistrationLookup;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class AttendanceService {

    private final ActivityAccess activities;
    private final RegistrationLookup registrations;
    private final AttendanceRepository attendances;
    private final Clock clock;

    AttendanceService(
            ActivityAccess activities, RegistrationLookup registrations, AttendanceRepository attendances,
            Clock clock) {
        this.activities = activities;
        this.registrations = registrations;
        this.attendances = attendances;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Result checkIn(String publicId, String mobile) {
        var published = activities.lockPublishedActivity(publicId);
        if (published.isEmpty()) {
            return new Result(Outcome.UNAVAILABLE, null);
        }

        var activity = published.get();
        var now = CampusTime.now(clock);
        var window = AttendanceWindow.at(activity.startsAt(), activity.endsAt(), now);
        if (window == AttendanceWindow.NOT_STARTED) {
            return new Result(Outcome.NOT_STARTED, null);
        }

        var registrationId = registrations.findId(activity.activityId(), mobile);
        if (registrationId.isPresent() && attendances.exists(registrationId.get())) {
            return new Result(Outcome.ALREADY_CHECKED_IN, null);
        }
        if (window == AttendanceWindow.ENDED) {
            return new Result(Outcome.ENDED, null);
        }
        if (registrationId.isEmpty()) {
            return new Result(Outcome.NOT_REGISTERED, null);
        }

        attendances.checkIn(registrationId.get(), now);
        attendances.log(registrationId.get(), "SCAN", now, now, null, null);
        return new Result(Outcome.CHECKED_IN, now);
    }

    record Result(Outcome outcome, LocalDateTime checkedInAt) {}

    enum Outcome {
        CHECKED_IN,
        ALREADY_CHECKED_IN,
        NOT_STARTED,
        ENDED,
        NOT_REGISTERED,
        UNAVAILABLE
    }
}
