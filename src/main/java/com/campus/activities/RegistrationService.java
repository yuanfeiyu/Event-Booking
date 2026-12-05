package com.campus.activities;

import java.time.Clock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
class RegistrationService {

    private final RegistrationRepository registrations;
    private final Clock clock;

    RegistrationService(RegistrationRepository registrations, Clock clock) {
        this.registrations = registrations;
        this.clock = clock;
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    Outcome register(String publicId, RegistrationForm form) {
        // Keep the activity locked through the capacity check and insert, even for its first registration.
        var window = registrations.lockPublishedActivity(publicId);
        if (window.isEmpty()) {
            return Outcome.UNAVAILABLE;
        }
        var activity = window.get();
        var now = CampusActivitiesApplication.campusTime(clock);
        if (!now.isBefore(activity.deadline())) {
            return Outcome.CLOSED;
        }
        if (!registrations.hasCollege(form.collegeId())) {
            return Outcome.UNKNOWN_COLLEGE;
        }
        if (registrations.exists(activity.activityId(), form.mobile())) {
            return Outcome.ALREADY_REGISTERED;
        }
        if (registrations.count(activity.activityId()) >= activity.capacity()) {
            return Outcome.FULL;
        }

        registrations.save(activity.activityId(), form, now);
        return Outcome.REGISTERED;
    }

    enum Outcome {
        REGISTERED,
        ALREADY_REGISTERED,
        FULL,
        CLOSED,
        UNKNOWN_COLLEGE,
        UNAVAILABLE
    }
}
