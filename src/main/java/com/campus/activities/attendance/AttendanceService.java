package com.campus.activities.attendance;

import java.time.Clock;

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
    Outcome checkIn(String publicId, String mobile) {
        var published = activities.lockPublishedActivity(publicId);
        if (published.isEmpty()) {
            return Outcome.UNAVAILABLE;
        }

        var activity = published.get();
        var now = CampusTime.now(clock);
        var window = AttendanceWindow.at(activity.startsAt(), activity.endsAt(), now);
        if (window == AttendanceWindow.NOT_STARTED) {
            return Outcome.NOT_STARTED;
        }

        var registrationId = registrations.findId(activity.activityId(), mobile);
        if (registrationId.isPresent() && attendances.exists(registrationId.get())) {
            return Outcome.ALREADY_CHECKED_IN;
        }
        if (window == AttendanceWindow.ENDED) {
            return Outcome.ENDED;
        }
        if (registrationId.isEmpty()) {
            return Outcome.NOT_REGISTERED;
        }

        attendances.checkIn(registrationId.get(), now);
        return Outcome.CHECKED_IN;
    }

    enum Outcome {
        CHECKED_IN,
        ALREADY_CHECKED_IN,
        NOT_STARTED,
        ENDED,
        NOT_REGISTERED,
        UNAVAILABLE
    }
}
