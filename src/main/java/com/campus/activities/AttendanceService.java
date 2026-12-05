package com.campus.activities;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class AttendanceService {

    private final ActivityRepository activities;
    private final RegistrationRepository registrations;
    private final AttendanceRepository attendances;
    private final Clock clock;

    AttendanceService(
            ActivityRepository activities, RegistrationRepository registrations, AttendanceRepository attendances,
            Clock clock) {
        this.activities = activities;
        this.registrations = registrations;
        this.attendances = attendances;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Outcome checkIn(String publicId, String mobile) {
        var published = activities.lockPublishedWindow(publicId);
        if (published.isEmpty()) {
            return Outcome.UNAVAILABLE;
        }

        var activity = published.get();
        var now = CampusActivitiesApplication.campusTime(clock);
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
